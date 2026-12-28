package app.dingen.android.data

/**
 * "New in Today" dismissed on this device (api.md §3.4, `todaySeenOn`).
 * Dismissing works at once and offline: the day is kept here, per account,
 * and sent to the server when it can be reached, also after a restart.
 * Pure, so it can be tested.
 */
object TodaySeen {
    /** The later of two days (ISO dates compare as text); null when both are. */
    fun later(a: String?, b: String?): String? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }

    /**
     * Whether the [pending] day still has to go to the server, which holds
     * [server]. A day the account already has, or an earlier one, is not
     * sent: the server stores what it is given, so a late retry must not
     * take back a later dismissal from another device.
     */
    fun shouldSend(pending: String?, server: String?): Boolean =
        pending != null && (server == null || pending > server)

    /** The key of an account's values on this device. */
    fun key(serverUrl: String, userId: String): String = "$serverUrl|$userId"
}
