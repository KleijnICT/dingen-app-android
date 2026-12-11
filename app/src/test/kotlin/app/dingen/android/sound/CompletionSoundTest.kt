package app.dingen.android.sound

import app.dingen.core.EntityTypes
import app.dingen.core.Write
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** When the completion sound plays (spec/entities.md 11), by what the output was asked to do. */
class CompletionSoundTest {
    private val loud = DeviceSound(ringerNormal = true, undisturbed = true, systemVolume = 5)

    private class Fixture(var on: Boolean = true, var device: DeviceSound, var time: Long = 1_000) {
        val rates = mutableListOf<Float>()
        val played get() = rates.size
        val sound = CompletionSound({ on }, { device }, { rates += it }, { time })
    }

    private fun status(type: String, id: String, status: String) =
        Write.Update(type, id, JsonObject(mapOf("status" to JsonPrimitive(status), "completedAt" to JsonPrimitive("2026-12-02T10:00:00.000Z"))))

    private fun reopened(id: String) =
        Write.Update(EntityTypes.TASK, id, JsonObject(mapOf("status" to JsonPrimitive("open"), "completedAt" to JsonNull)))

    @Test
    fun completingATaskOrProjectPlaysOnce() {
        val f = Fixture(device = loud)
        f.sound.edited(listOf(status(EntityTypes.TASK, "t1", "completed")))
        assertEquals(1, f.played)
        f.time += 5_000
        f.sound.edited(listOf(status(EntityTypes.PROJECT, "p1", "completed")))
        assertEquals(2, f.played)
    }

    @Test
    fun aSelectionPlaysOnce() {
        val f = Fixture(device = loud)
        f.sound.edited((1..7).map { status(EntityTypes.TASK, "t$it", "completed") })
        assertEquals(1, f.played)
    }

    @Test
    fun aRepeatingTaskWithItsNextInstancePlaysOnce() {
        val f = Fixture(device = loud)
        val next = Write.Create(EntityTypes.TASK, JsonObject(mapOf("id" to JsonPrimitive("t2"), "status" to JsonPrimitive("open"))))
        f.sound.edited(listOf(status(EntityTypes.TASK, "t1", "completed"), next))
        assertEquals(1, f.played)
    }

    @Test
    fun nothingElsePlays() {
        val f = Fixture(device = loud)
        f.sound.edited(listOf(reopened("t1")))
        f.sound.edited(listOf(status(EntityTypes.TASK, "t1", "canceled")))
        f.sound.edited(listOf(Write.Update(EntityTypes.TASK, "t1", JsonObject(mapOf("deleted" to JsonPrimitive(true))))))
        f.sound.edited(listOf(Write.Update(EntityTypes.CHECKLIST_ITEM, "c1", JsonObject(mapOf("done" to JsonPrimitive(false))))))
        f.sound.edited(listOf(Write.Update(EntityTypes.CHECKLIST_ITEM, "c1", JsonObject(mapOf("title" to JsonPrimitive("done"))))))
        f.sound.edited(listOf(Write.Update(EntityTypes.TASK, "t1", JsonObject(mapOf("title" to JsonPrimitive("completed"))))))
        // A task made already completed is not the user checking something off.
        f.sound.edited(listOf(Write.Create(EntityTypes.TASK, JsonObject(mapOf("id" to JsonPrimitive("t3"), "status" to JsonPrimitive("completed"))))))
        f.sound.edited(emptyList())
        assertEquals(0, f.played)
    }

    @Test
    fun aChecklistItemPlaysTwoSemitonesHigher() {
        val f = Fixture(device = loud)
        val tick = Write.Update(EntityTypes.CHECKLIST_ITEM, "c1", JsonObject(mapOf("done" to JsonPrimitive(true))))
        f.sound.edited(listOf(tick))
        assertEquals(listOf(CompletionSound.CHECKLIST_RATE), f.rates)
        assertEquals(1.122f, CompletionSound.CHECKLIST_RATE, 0.0005f)
        // The same gap: a task right after is not a second sound.
        f.time += CompletionSound.GAP_MS - 1
        f.sound.edited(listOf(status(EntityTypes.TASK, "t1", "completed")))
        assertEquals(1, f.played)
        // A task completed together with a checklist write is the task's tone.
        f.time += 5_000
        f.sound.edited(listOf(tick, status(EntityTypes.TASK, "t2", "completed")))
        assertEquals(listOf(CompletionSound.CHECKLIST_RATE, 1f), f.rates)
        // Off is off; a quiet device is silent.
        f.on = false
        f.time += 5_000
        f.sound.edited(listOf(tick))
        f.on = true
        f.device = loud.copy(ringerNormal = false)
        f.sound.edited(listOf(tick))
        assertEquals(2, f.played)
    }

    @Test
    fun theSettingSwitchesItOffButTheButtonStillPlays() {
        val f = Fixture(on = false, device = loud)
        f.sound.edited(listOf(status(EntityTypes.TASK, "t1", "completed")))
        assertEquals(0, f.played)
        f.sound.preview()
        assertEquals(1, f.played)
    }

    @Test
    fun followsTheDevice() {
        assertTrue(CompletionSound.audible(loud))
        assertFalse(CompletionSound.audible(loud.copy(ringerNormal = false)))
        assertFalse(CompletionSound.audible(loud.copy(undisturbed = false)))
        assertFalse(CompletionSound.audible(loud.copy(systemVolume = 0)))
        for (quiet in listOf(loud.copy(ringerNormal = false), loud.copy(undisturbed = false), loud.copy(systemVolume = 0))) {
            val f = Fixture(device = quiet)
            f.sound.edited(listOf(status(EntityTypes.TASK, "t1", "completed")))
            f.sound.preview()
            assertEquals(0, f.played)
        }
    }

    @Test
    fun aBurstIsOneSound() {
        val f = Fixture(device = loud)
        f.sound.edited(listOf(status(EntityTypes.TASK, "t1", "completed")))
        f.time += CompletionSound.GAP_MS - 1
        f.sound.edited(listOf(status(EntityTypes.TASK, "t2", "completed")))
        assertEquals(1, f.played)
        f.time += CompletionSound.GAP_MS
        f.sound.edited(listOf(status(EntityTypes.TASK, "t3", "completed")))
        assertEquals(2, f.played)
    }

    @Test
    fun aFailingOutputOrDeviceIsSilenceNotAnError() {
        val broken = CompletionSound({ true }, { loud }, { error("no audio") }, { 0 })
        broken.edited(listOf(status(EntityTypes.TASK, "t1", "completed")))
        val blind = CompletionSound({ true }, { error("no audio service") }, { error("must not play") }, { 0 })
        blind.preview()
    }

    @Test
    fun theFileIsTheOneOfTheMainRepository() {
        val bytes = File("src/main/res/raw/complete.wav").readBytes()
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        assertEquals(SHA256, hash)
    }

    private companion object {
        /** assets/sounds/complete.wav of dingen-app; scripts/update-sound.sh prints the new one. */
        const val SHA256 = "73da867c31519e422c5fd38a8ff3fa9d963b4d989abba28252f6d23fac3c06cd"
    }
}
