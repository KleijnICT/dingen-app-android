package app.dingen.android.ui

import java.net.URI

/**
 * The links in a text, as the web app finds them (`linkify.ts`): http,
 * https and bare `www.` addresses, without trailing punctuation or an
 * unbalanced closing bracket, and only with a host that has a dot (or is
 * localhost). Not in the spec (SPEC-GAPS.md).
 */
object Links {
    private val URL_START = Regex("""(?:https?://|www\.)[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val PAIRS = mapOf(')' to '(', ']' to '[', '}' to '{')
    private const val TRAILING = ".,;:!?'\"*_~"

    private fun trimEnd(url: String): String {
        var end = url.length
        while (end > 0) {
            val ch = url[end - 1]
            if (ch in TRAILING) {
                end--
                continue
            }
            val open = PAIRS[ch]
            if (open != null) {
                val body = url.substring(0, end)
                if (body.count { it == ch } > body.count { it == open }) {
                    end--
                    continue
                }
            }
            break
        }
        return url.substring(0, end)
    }

    private fun hrefOf(text: String): String? {
        val href = if (text.startsWith("www.", ignoreCase = true)) "https://$text" else text
        return try {
            val uri = URI(href)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host ?: return null
            if (scheme != "http" && scheme != "https") null
            else if (host.contains('.') || host == "localhost") href
            else null
        } catch (_: Exception) {
            null
        }
    }

    /** The links in [text], in order, as (shown text, address). */
    fun find(text: String): List<Pair<String, String>> =
        URL_START.findAll(text).mapNotNull { match ->
            val trimmed = trimEnd(match.value)
            hrefOf(trimmed)?.let { trimmed to it }
        }.toList()
}
