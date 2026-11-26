package app.dingen.core

/**
 * Hybrid logical clock timestamps (protocol.md section 3).
 *
 * A timestamp is `<wall, 15 digits>:<counter, 5 digits>:<clientId>` and
 * compares as a plain string by code unit.
 */
object Hlc {
    const val MAX_COUNTER = 99999

    data class Parts(val wall: Long, val counter: Int, val clientId: String)

    fun format(wall: Long, counter: Int, clientId: String): String =
        wall.toString().padStart(15, '0') + ":" + counter.toString().padStart(5, '0') + ":" + clientId

    /** Splits a timestamp; null when it does not have the three parts. */
    fun parse(ts: String): Parts? {
        val parts = ts.split(":", limit = 3)
        if (parts.size != 3) return null
        val wall = parts[0].toLongOrNull() ?: return null
        val counter = parts[1].toIntOrNull() ?: return null
        return Parts(wall, counter, parts[2])
    }

    /** Ordinal comparison: -1, 0 or 1. Kotlin compares strings by UTF-16 code unit. */
    fun compare(a: String, b: String): Int = Integer.signum(a.compareTo(b))
}

/**
 * The clock of one replica. The state is not stored: at start-up the client
 * calls [receive] for every timestamp in the replica (protocol.md 3.5).
 */
class HlcClock(
    val clientId: String,
    private val wallClock: () -> Long = System::currentTimeMillis,
) {
    private var lastWall = 0L
    private var counter = 0

    /** A timestamp for a local change, strictly after every earlier one. */
    @Synchronized
    fun now(): String {
        val wall = wallClock()
        if (wall > lastWall) {
            lastWall = wall
            counter = 0
        } else {
            counter += 1
        }
        normalize()
        return Hlc.format(lastWall, counter, clientId)
    }

    /** Takes in a timestamp seen from elsewhere, so later local ones sort after it. */
    @Synchronized
    fun receive(remote: String) {
        val parts = Hlc.parse(remote) ?: return
        val wall = wallClock()
        val maxWall = maxOf(wall, lastWall, parts.wall)
        counter = when {
            maxWall == lastWall && maxWall == parts.wall -> maxOf(counter, parts.counter) + 1
            maxWall == lastWall -> counter + 1
            maxWall == parts.wall -> parts.counter + 1
            else -> 0
        }
        lastWall = maxWall
        normalize()
    }

    /**
     * A counter above 99999 would not match the timestamp pattern. The
     * protocol leaves this case open; moving to the next millisecond keeps
     * the clock strictly increasing and the timestamp valid.
     */
    private fun normalize() {
        if (counter > Hlc.MAX_COUNTER) {
            lastWall += 1
            counter = 0
        }
    }
}
