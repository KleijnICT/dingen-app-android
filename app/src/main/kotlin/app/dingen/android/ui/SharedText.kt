package app.dingen.android.ui

/** Text shared from another app as a task: a title of one line, the rest as notes. */
object SharedText {
    private const val MAX_TITLE = 200

    fun toTask(subject: String, text: String): Pair<String, String> {
        val s = subject.trim()
        val t = text.trim()
        if (s.isNotEmpty()) return s.take(MAX_TITLE) to t
        val first = t.lineSequence().firstOrNull()?.trim().orEmpty()
        // A shared link alone keeps the link in the notes too, so it can be opened.
        if (first.length > MAX_TITLE || Links.find(first).isNotEmpty()) return first.take(MAX_TITLE) to t
        return first to t.substringAfter('\n', "").trim()
    }
}
