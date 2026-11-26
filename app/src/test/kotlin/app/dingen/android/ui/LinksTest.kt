package app.dingen.android.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class LinksTest {
    @Test
    fun findsLinksWithoutTrailingPunctuation() {
        val text = "See https://example.com/a(b), and www.dingen.app. Not http://nodot or ftp://x.org!"
        assertEquals(
            listOf("https://example.com/a(b)" to "https://example.com/a(b)", "www.dingen.app" to "https://www.dingen.app"),
            Links.find(text),
        )
    }

    @Test
    fun dropsAnUnbalancedClosingBracket() {
        assertEquals(listOf("https://example.com/x" to "https://example.com/x"), Links.find("(https://example.com/x)"))
    }
}
