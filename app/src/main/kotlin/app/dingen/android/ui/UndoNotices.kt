package app.dingen.android.ui

import app.dingen.core.Write
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What an action on a selection did (entities.md §11); its words are in the strings. */
enum class BulkKind { COMPLETED, CANCELED, REOPENED, DELETED, MOVED, RESCHEDULED }

/** The notice after an action on a selection, with the writes that undo it. */
data class UndoNotice(val id: Long, val kind: BulkKind, val count: Int, val undo: List<Write>)

/**
 * The one notice that can show: only the latest action on a selection can be
 * undone, so a newer one replaces it.
 */
object UndoNotices {
    /** How long the notice stays while the app is in front and nobody holds it. */
    const val SHOW_MS = 8000L

    private val _notice = MutableStateFlow<UndoNotice?>(null)
    val notice: StateFlow<UndoNotice?> = _notice.asStateFlow()
    private var lastId = 0L

    @Synchronized
    fun show(kind: BulkKind, count: Int, undo: List<Write>) {
        lastId += 1
        _notice.value = UndoNotice(lastId, kind, count, undo)
    }

    /** The notice that shows, which then goes; null when none shows. */
    @Synchronized
    fun take(): UndoNotice? = _notice.value.also { _notice.value = null }

    /** Closes the notice with [id] without undoing; a newer one stays. */
    @Synchronized
    fun dismiss(id: Long) {
        if (_notice.value?.id == id) _notice.value = null
    }
}
