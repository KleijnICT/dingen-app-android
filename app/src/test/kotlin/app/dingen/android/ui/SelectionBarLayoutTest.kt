package app.dingen.android.ui

import app.dingen.android.ui.BarButton.ASSIGN
import app.dingen.android.ui.BarButton.DELETE
import app.dingen.android.ui.BarButton.MOVE
import app.dingen.android.ui.BarButton.TAGS
import app.dingen.android.ui.BarButton.WHEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The selection bar of entities.md §11 (widths in dp; the Jelly Star is 320 dp wide). */
class SelectionBarLayoutTest {
    private val full = 125f // "2 geselecteerd" at 18 sp
    private val number = 11f
    private val all = SelectionBarLayout.ORDER
    private val several = all - ASSIGN

    @Test
    fun theOrderIsFixed() {
        assertEquals(listOf(WHEN, MOVE, TAGS, ASSIGN, DELETE), SelectionBarLayout.ORDER)
        assertEquals(listOf(ASSIGN, TAGS, MOVE, DELETE), SelectionBarLayout.OVERFLOW)
    }

    @Test
    fun aWidePhoneShowsEverythingInOrder() {
        val plan = SelectionBarLayout.plan(600f, all, extras = false, full, number)
        assertEquals(BarPlan(all, emptyList(), menu = false, fullTitle = true), plan)
    }

    @Test
    fun theJellyStarKeepsWhenAndDeleteAndPutsTheRestInTheMenuInBarOrder() {
        val plan = SelectionBarLayout.plan(320f, several, extras = false, full, number)
        assertEquals(listOf(WHEN, DELETE), plan.shown)
        assertEquals(listOf(MOVE, TAGS), plan.more)
        assertTrue(plan.menu)
        assertFalse(plan.fullTitle)
        // Close, the buttons, ⋮, the gap and Complete leave the number its room.
        val used = SelectionBarLayout.FIXED + (plan.shown.size + 1 + 1) * SelectionBarLayout.BUTTON + SelectionBarLayout.GAP
        assertTrue(320f - used >= number)
    }

    @Test
    fun buttonsGoOneByOneAssignFirst() {
        assertEquals(all to emptyList<BarButton>(), SelectionBarLayout.split(all, 5, extras = false))
        // One place short: ⋮ takes a place too, so Assign and Tags go.
        assertEquals(listOf(WHEN, MOVE, DELETE) to listOf(TAGS, ASSIGN), SelectionBarLayout.split(all, 4, extras = false))
        assertEquals(listOf(WHEN, DELETE) to listOf(MOVE, TAGS, ASSIGN), SelectionBarLayout.split(all, 3, extras = false))
        assertEquals(listOf(WHEN) to listOf(MOVE, TAGS, ASSIGN, DELETE), SelectionBarLayout.split(all, 2, extras = false))
    }

    @Test
    fun whenNeverGoes() {
        assertEquals(listOf(WHEN) to listOf(MOVE, TAGS, ASSIGN, DELETE), SelectionBarLayout.split(all, 0, extras = false))
    }

    @Test
    fun anOtherActionAlwaysTakesThePlaceOfTheMenu() {
        assertEquals(listOf(WHEN, MOVE, TAGS, DELETE) to listOf(ASSIGN), SelectionBarLayout.split(all, 5, extras = true))
        assertEquals(all to emptyList<BarButton>(), SelectionBarLayout.split(all, 6, extras = true))
    }

    @Test
    fun largeTextGivesUpButtonsBeforeTheNumber() {
        val plan = SelectionBarLayout.plan(320f, several, extras = false, full * 2, 40f)
        val used = SelectionBarLayout.FIXED + (plan.shown.size + 1 + 1) * SelectionBarLayout.BUTTON + SelectionBarLayout.GAP
        assertTrue(320f - used >= 40f || plan.shown == listOf(WHEN))
    }
}
