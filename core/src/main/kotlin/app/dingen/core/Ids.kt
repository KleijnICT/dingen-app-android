package app.dingen.core

import java.security.SecureRandom

/** Identifiers (protocol.md section 2). */
object Ids {
    const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val ULID_PATTERN = Regex("^[0-9A-HJKMNP-TV-Z]{26}$")
    private val CLIENT_ID_PATTERN = Regex("^[0-9A-Z]{1,64}$")
    private val random = SecureRandom()

    /** A new ULID: 10 characters of time, 16 random characters. */
    fun ulid(nowMillis: Long = System.currentTimeMillis()): String {
        val chars = CharArray(26)
        var t = nowMillis
        for (i in 9 downTo 0) {
            chars[i] = ALPHABET[(t % 32).toInt()]
            t /= 32
        }
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        for (i in 0 until 16) chars[10 + i] = ALPHABET[(bytes[i].toInt() and 0xff) % 32]
        return String(chars)
    }

    fun isUlid(value: String): Boolean = ULID_PATTERN.matches(value)

    /** A new client id: 8 random characters. Made once per replica. */
    fun clientId(): String {
        val bytes = ByteArray(8)
        random.nextBytes(bytes)
        return buildString { for (b in bytes) append(ALPHABET[(b.toInt() and 0xff) % 32]) }
    }

    fun isClientId(value: String): Boolean = CLIENT_ID_PATTERN.matches(value)
}
