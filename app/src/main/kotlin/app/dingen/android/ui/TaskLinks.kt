package app.dingen.android.ui

import java.net.URI
import java.net.URLDecoder

/**
 * Links to a task: the web app's `<server>/<path>?task=<id>` (router.ts) and
 * this app's own `dingen://task/<id>`.
 */
object TaskLinks {
    /** The task id in a link, or null when it is no task link. */
    fun idOf(text: String): String? {
        val link = text.trim()
        if (link.isEmpty() || link.any { it.isWhitespace() }) return null
        val uri = runCatching { URI(link) }.getOrNull() ?: return null
        if (uri.scheme == "dingen" && uri.host == "task") return uri.path?.trim('/')?.takeIf { it.isNotEmpty() }
        if (uri.scheme != "http" && uri.scheme != "https") return null
        for (part in (uri.rawQuery ?: return null).split('&')) {
            val (key, value) = part.split('=', limit = 2).let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "") }
            if (key == "task" && value.isNotEmpty()) return URLDecoder.decode(value, "UTF-8")
        }
        return null
    }

    /** The web app's link to a task on [serverUrl], to share. */
    fun webLink(serverUrl: String, taskId: String): String = serverUrl.trimEnd('/') + "/?task=" + taskId
}
