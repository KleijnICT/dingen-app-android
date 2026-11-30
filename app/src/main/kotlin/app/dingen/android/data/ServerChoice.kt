package app.dingen.android.data

/**
 * Which server the sign-in form talks to. Dingen needs a server somebody
 * runs, so "Self-hosted" with its address is the first choice; Dingen's own
 * server, by invitation, is the second.
 */
object ServerChoice {
    /** Dingen's own server, by invitation. */
    const val HOSTED = "https://doe.dingen.app"

    /** Where to read how to run a server. */
    const val DOCS = "https://dingen.app/docs/"

    /**
     * Whether the form starts on "Self-hosted": the choice the user made
     * before ([remembered]), else what the last address ([last]) says, and
     * for someone new: yes.
     */
    fun startsSelfHosted(remembered: Boolean?, last: String?): Boolean =
        remembered ?: (last == null || !isHosted(last))

    /** The address to sign in at: the hosted one, or the one the user typed. */
    fun serverUrl(selfHosted: Boolean, address: String): String =
        if (selfHosted && address.isNotBlank()) address.trim() else HOSTED

    /** True when [url] is the hosted service, written in any of the usual ways. */
    fun isHosted(url: String): Boolean = normalize(url) == normalize(HOSTED)

    private fun normalize(url: String): String {
        var text = url.trim().lowercase().trimEnd('/')
        if (!text.contains("://")) text = "https://$text"
        return text
    }
}
