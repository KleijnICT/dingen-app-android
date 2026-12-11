package app.dingen.android.sound

import app.dingen.core.EntityTypes
import app.dingen.core.Write
import app.dingen.core.string

/** What the device says about sound at this moment. */
data class DeviceSound(
    /** The ringer is on: not silent and not vibrate. */
    val ringerNormal: Boolean,
    /** Do not disturb is off. */
    val undisturbed: Boolean,
    /** The volume of system sounds, 0 when muted. */
    val systemVolume: Int,
)

/** Plays the file once, at [rate] (1 as it is; higher is a higher tone). Whatever goes wrong is silence. */
fun interface SoundOutput {
    fun play(rate: Float)
}

/**
 * The soft sound when you check something off (spec/entities.md 11): when
 * it plays. Pure, so the rule is tested without a device; [SoundPoolOutput]
 * is the part that makes sound.
 *
 * It plays for the user's own completing of a task or project in this app,
 * once for a selection, and not for reopening, canceling, deleting or
 * anything that arrives by sync: those never come here, since only
 * [app.dingen.android.ui.Editor] calls [edited], with the writes of a
 * toggle. Ticking off a checklist item plays the same sound two semitones
 * higher ([CHECKLIST_RATE]), so it differs from a whole task; the Editor
 * sends only a tick from open to done.
 */
class CompletionSound(
    private val enabled: () -> Boolean,
    private val device: () -> DeviceSound,
    private val output: SoundOutput,
    private val now: () -> Long,
) {
    private var lastPlayed: Long? = null

    /** The writes of one action of the user: one sound when they complete something. */
    fun edited(writes: List<Write>) {
        val rate = when {
            completes(writes) -> 1f
            ticksChecklistItem(writes) -> CHECKLIST_RATE
            else -> return
        }
        if (enabled()) play(rate)
    }

    /** The button in Settings: plays whatever the setting says, but still follows the device. */
    fun preview() = play(1f)

    private fun play(rate: Float) {
        val time = now()
        // A burst (two taps at once) is one sound, as in the web app.
        val last = lastPlayed
        if (last != null && time - last < GAP_MS) return
        if (!audible(runCatching(device).getOrNull() ?: return)) return
        lastPlayed = time
        runCatching { output.play(rate) }
    }

    companion object {
        const val GAP_MS = 150L

        /** A checklist item: two semitones higher (2^(2/12)), as in the web and Linux apps. */
        const val CHECKLIST_RATE = 1.122f
        private const val COMPLETED = "completed"

        /** True when these writes complete a task or a project. */
        fun completes(writes: List<Write>): Boolean = writes.any { write ->
            write is Write.Update &&
                (write.entityType == EntityTypes.TASK || write.entityType == EntityTypes.PROJECT) &&
                write.fields.string("status") == COMPLETED
        }

        /** True when these writes tick a checklist item off. */
        fun ticksChecklistItem(writes: List<Write>): Boolean = writes.any { write ->
            write is Write.Update && write.entityType == EntityTypes.CHECKLIST_ITEM &&
                write.fields["done"]?.let { it is kotlinx.serialization.json.JsonPrimitive && it.content == "true" } == true
        }

        /** Silent in silent or vibrate mode, in do not disturb, and with system sounds muted. */
        fun audible(device: DeviceSound): Boolean =
            device.ringerNormal && device.undisturbed && device.systemVolume > 0
    }
}
