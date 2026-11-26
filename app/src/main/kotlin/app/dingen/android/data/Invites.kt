package app.dingen.android.data

import java.net.URI
import java.net.URLDecoder

/**
 * Invitations (api.md 5.1, 5.5): the link is `<server>/?invite=<secret>`. A
 * person may paste the link or only the secret.
 */
object Invites {
    /** The secret in what was pasted: the `invite` parameter of a link, or the text itself; null when empty. */
    fun secretOf(pasted: String?): String? {
        val text = pasted?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (!text.contains("://") && !text.contains("?")) return text
        val query = runCatching { URI(text).rawQuery }.getOrNull() ?: text.substringAfter('?', "")
        for (part in query.split('&')) {
            val (key, value) = part.split('=', limit = 2).let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "") }
            if (key == "invite" && value.isNotEmpty()) return URLDecoder.decode(value, "UTF-8")
        }
        return null
    }

    /** The link to hand out for a new invitation's secret. */
    fun linkFor(serverUrl: String, secret: String): String = serverUrl.trimEnd('/') + "/?invite=" + secret
}
