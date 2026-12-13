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

    /** Complete is last, after a gap: never next to When or any other button (entities.md §11). */
    private fun assertCompleteStandsApart() {
        val done = rule.onNodeWithTag("selection-done").assertIsDisplayed().getUnclippedBoundsInRoot()
        val before = rule.onNodeWithTag("selection-more").getUnclippedBoundsInRoot()
        assertTrue("gap is ${done.left - before.right}", done.left - before.right >= 16.dp)
        val whenButton = rule.onNodeWithTag("selection-when").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(whenButton.right < done.left)
    }

    @Test
    fun oneTaskOnANarrowPhone() {
        val opened = show(320, 1)
        assertOneRow()
        rule.onNodeWithTag("selection-cancel").assertIsDisplayed().assertWidthIsAtLeast(40.dp)
        rule.onNodeWithTag("selection-title").assertIsDisplayed().assertTextEquals("1")
        assertCompleteStandsApart()
        rule.onNodeWithTag("selection-delete").assertIsDisplayed()
        rule.onNodeWithTag("selection-move").assertDoesNotExist()
        rule.onNodeWithTag("selection-more").performClick()
        rule.onNodeWithTag("selection-move").assertIsDisplayed()
        rule.onNodeWithTag("selection-reminder").assertIsDisplayed().performClick()
        assertEquals(listOf("reminder"), opened)
    }

    @Test
    fun twoTasksOnANarrowPhone() {
        val opened = show(320, 2)
        assertOneRow()
        rule.onNodeWithTag("selection-cancel").assertIsDisplayed().assertWidthIsAtLeast(40.dp)
        rule.onNodeWithTag("selection-title").assertIsDisplayed().assertTextEquals("2")
        assertCompleteStandsApart()
        rule.onNodeWithTag("selection-delete").assertIsDisplayed()
        rule.onNodeWithTag("selection-done").performClick()
        assertEquals(listOf("done"), opened)
    }

    // A wide bar is checked by SelectionBarLayoutTest: the emulator profile is 320 dp wide.
}
