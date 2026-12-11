package app.dingen.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.height
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.dingen.android.ui.theme.DingenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The selection bar on a phone as narrow as the Jelly Star (320 dp). */
class SelectionBarTest {
    @get:Rule
    val rule = createComposeRule()

    private fun show(width: Int, count: Int): MutableList<String> {
        val opened = mutableListOf<String>()
        val selection = Selection().apply { (1..count).forEach { toggle("t$it") } }
        rule.setContent {
            DingenTheme(dark = false) {
                Box(Modifier.width(width.dp)) {
                    SelectionBar(selection, onSheet = { opened += it }, onComplete = { opened += "done" })
                }
            }
        }
        return opened
    }

    /** One row: no taller than a normal top bar (64 dp) with a little slack. */
    private fun assertOneRow() {
        val height = rule.onNodeWithTag("selection-bar").getUnclippedBoundsInRoot().height
        assertTrue("bar is $height high", height <= 72.dp)
    }

    @Test
    fun oneTaskOnANarrowPhone() {
        val opened = show(320, 1)
        assertOneRow()
        rule.onNodeWithTag("selection-cancel").assertIsDisplayed().assertWidthIsAtLeast(40.dp)
        rule.onNodeWithTag("selection-title").assertIsDisplayed().assertTextEquals("1")
        rule.onNodeWithTag("selection-done").assertIsDisplayed()
        rule.onNodeWithTag("selection-delete").assertDoesNotExist()
        rule.onNodeWithTag("selection-more").assertIsDisplayed().performClick()
        rule.onNodeWithTag("selection-delete").assertIsDisplayed().performClick()
        assertEquals(listOf("delete"), opened)
    }

    @Test
    fun twoTasksOnANarrowPhone() {
        show(320, 2)
        assertOneRow()
        rule.onNodeWithTag("selection-cancel").assertIsDisplayed().assertWidthIsAtLeast(40.dp)
        rule.onNodeWithTag("selection-title").assertIsDisplayed().assertTextEquals("2")
        rule.onNodeWithTag("selection-delete").assertIsDisplayed()
        rule.onNodeWithTag("selection-more").assertDoesNotExist()
    }

    // A wide bar is checked by SelectionBarLayoutTest: the emulator profile is 320 dp wide.
}
