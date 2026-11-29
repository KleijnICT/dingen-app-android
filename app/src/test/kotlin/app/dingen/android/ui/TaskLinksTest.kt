package app.dingen.android.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskLinksTest {
    @Test
    fun readsTaskLinks() {
        assertEquals("01ABC", TaskLinks.idOf("https://dingen.example.com/today?task=01ABC"))
        assertEquals("01ABC", TaskLinks.idOf("https://dingen.example.com/?x=1&task=01ABC"))
        assertEquals("01ABC", TaskLinks.idOf("dingen://task/01ABC"))
        assertEquals(null, TaskLinks.idOf("https://dingen.example.com/today"))
        assertEquals(null, TaskLinks.idOf("Buy milk"))
        assertEquals("https://x.org/?task=T", TaskLinks.webLink("https://x.org/", "T"))
    }
}
