package app.dingen.android.data

/**
 * Which server the sign-in form talks to. By default the hosted service;
 * "Self-hosted" lets the user give another address, as Bitwarden does.
 */
object ServerChoice {
    const val HOSTED = "https://doe.dingen.app"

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
