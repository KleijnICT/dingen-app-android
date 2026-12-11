package app.dingen.android.sound

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import app.dingen.android.R

/**
 * The completion sound through [SoundPool], as a system sound effect: the
 * usage "assistance sonification" goes to the system stream, which Android
 * mutes in silent and vibrate mode. A SoundPool never asks for the audio
 * focus, so music and other audio keep playing at their own level.
 *
 * The file is `res/raw/complete.wav`, the same file as in every client:
 * full volume of the stream on both channels, at rate 1, or a little faster
 * for a checklist item (a higher tone, see [CompletionSound.CHECKLIST_RATE]).
 */
class SoundPoolOutput(private val context: Context) : SoundOutput {
    private var pool: SoundPool? = null
    private var sound = 0
    private var loaded = false
    private var waiting: Float? = null

    /** Loads the file, so the first check has no delay. Safe to call again. */
    @Synchronized
    fun prepare() {
        if (pool != null) return
        runCatching {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val made = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attributes).build()
            made.setOnLoadCompleteListener { _, _, status ->
                synchronized(this) {
                    loaded = status == 0
                    val rate = waiting
                    if (loaded && rate != null) start(rate)
                    waiting = null
                }
            }
            pool = made
            sound = made.load(context, R.raw.complete, 1)
        }
    }

    @Synchronized
    override fun play(rate: Float) {
        prepare()
        // Asked before the file was read (the very first sound): it plays when it is.
        if (loaded) start(rate) else waiting = rate
    }

    private fun start(rate: Float) {
        runCatching { pool?.play(sound, 1f, 1f, 1, 0, rate) }
    }

    companion object {
        /** The ringer, do not disturb and the system volume of this device, now. */
        fun deviceSound(context: Context): DeviceSound {
            val audio = context.getSystemService(AudioManager::class.java)
            val notifications = context.getSystemService(NotificationManager::class.java)
            val filter = notifications?.currentInterruptionFilter
            return DeviceSound(
                ringerNormal = audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL,
                // "Unknown" is what a device without do not disturb answers.
                undisturbed = filter == null ||
                    filter == NotificationManager.INTERRUPTION_FILTER_ALL ||
                    filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN,
                systemVolume = audio?.getStreamVolume(AudioManager.STREAM_SYSTEM) ?: 0,
            )
        }
    }
}
