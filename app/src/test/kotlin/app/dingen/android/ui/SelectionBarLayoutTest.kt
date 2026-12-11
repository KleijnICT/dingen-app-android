package app.dingen.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the selection bar shares its width (dp); the Jelly Star is 320 dp wide. */
class SelectionBarLayoutTest {
    private val full = 125f // "1 geselecteerd" at 18 sp
    private val number = 11f

    @Test
    fun aWidePhoneShowsEverything() {
        val plan = SelectionBarLayout.plan(540f, 7, full, number)
        assertEquals(BarPlan(7, overflow = false, fullTitle = true), plan)
    }

    @Test
    fun theJellyStarWithOneTaskPutsTheRestInTheMenu() {
        val plan = SelectionBarLayout.plan(320f, 7, full, number)
        assertTrue(plan.overflow)
        assertEquals(4, plan.shown)
        assertFalse(plan.fullTitle)
        // Close, the shown buttons and ⋮ leave the number its room.
        val used = SelectionBarLayout.FIXED + (plan.shown + 1) * SelectionBarLayout.BUTTON
        assertTrue(320f - used >= number)
    }

    @Test
    fun theJellyStarWithTwoTasksFitsItsFiveButtonsAndTheNumber() {
        val plan = SelectionBarLayout.plan(320f, 5, full, number)
        assertEquals(BarPlan(5, overflow = false, fullTitle = false), plan)
    }

    @Test
    fun largeTextGivesUpButtonsBeforeTheNumber() {
        val plan = SelectionBarLayout.plan(320f, 5, full * 2, 40f)
        assertTrue(plan.overflow)
        val used = SelectionBarLayout.FIXED + (plan.shown + 1) * SelectionBarLayout.BUTTON
        assertTrue(320f - used >= 40f)
    }

    @Test
    fun neverBelowNothing() {
        val plan = SelectionBarLayout.plan(100f, 7, full, number)
        assertEquals(0, plan.shown)
        assertTrue(plan.overflow)
    }
}
