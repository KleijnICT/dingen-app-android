package app.dingen.android.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SharedTextTest {
    @Test
    fun firstLineIsTheTitle() {
        assertEquals("Buy milk" to "2 litres", SharedText.toTask("", "Buy milk\n2 litres"))
        assertEquals("Article" to "https://example.com/a", SharedText.toTask("Article", "https://example.com/a"))
        assertEquals("https://example.com/a" to "https://example.com/a", SharedText.toTask("", "https://example.com/a"))
    }
}
