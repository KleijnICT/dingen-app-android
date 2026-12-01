package app.dingen.android.ui

import app.dingen.android.ui.WhenChoices.Key
import app.dingen.core.When
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhenChoicesTest {
    private val today = "2026-12-01" // a Tuesday

    private fun of(current: When, daypart: String?, forProject: Boolean = false) = WhenChoices.of(current, daypart, today, forProject)

    @Test
    fun todayAndThisEveningAreTwoChoicesForTheSameDay() {
        val choices = of(When.Inbox, null)
        assertEquals(listOf(Key.INBOX, Key.TODAY, Key.EVENING, Key.TOMORROW, Key.NEXT_WEEK, Key.ANYTIME, Key.SOMEDAY), choices.map { it.key })
        val day = choices.first { it.key == Key.TODAY }
        val evening = choices.first { it.key == Key.EVENING }
        assertEquals(today, day.date)
        assertEquals(null, day.daypart)
        assertEquals(today, evening.date)
        assertEquals("evening", evening.daypart)
        assertTrue(day.close && evening.close)
    }

    @Test
    fun oneOfTheTwoIsActiveForATaskOfToday() {
        fun active(daypart: String?, date: String = today) = of(When.OnDate(date), daypart).filter { it.active }.map { it.key }
        assertEquals(listOf(Key.TODAY), active(null))
        assertEquals(listOf(Key.EVENING), active("evening"))
        // A stored morning or afternoon reads as none.
        assertEquals(listOf(Key.TODAY), active("morning"))
        assertEquals(listOf(Key.TODAY), active("afternoon"))
        // An earlier date still counts as today.
        assertEquals(listOf(Key.EVENING), active("evening", "2026-11-28"))
    }

    @Test
    fun aLaterDateKeepsTheEveningAndLeavesTheSheetOpen() {
        val tomorrow = of(When.OnDate(today), "evening").first { it.key == Key.TOMORROW }
        assertEquals("2026-12-02", tomorrow.date)
        assertEquals("evening", tomorrow.daypart)
        assertFalse(tomorrow.close)
        // Next week: the next Monday.
        assertEquals("2026-12-07", of(When.Inbox, null).first { it.key == Key.NEXT_WEEK }.date)
        // A morning is never passed on.
        assertEquals(null, of(When.OnDate(today), "morning").first { it.key == Key.TOMORROW }.daypart)
    }

    @Test
    fun withoutADateThereIsNoEvening() {
        for (key in listOf(Key.INBOX, Key.ANYTIME, Key.SOMEDAY)) {
            val c = of(When.OnDate(today), "evening").first { it.key == key }
            assertEquals(null, c.daypart)
            assertTrue(c.close)
        }
    }

    @Test
    fun aProjectHasNoInboxAndNoEvening() {
        val choices = of(When.OnDate(today), "evening", forProject = true)
        assertEquals(listOf(Key.TODAY, Key.TOMORROW, Key.NEXT_WEEK, Key.ANYTIME, Key.SOMEDAY), choices.map { it.key })
        assertTrue(choices.all { it.daypart == null && it.close })
        assertFalse(WhenChoices.showsEveningSwitch(When.OnDate("2026-12-05"), today, forProject = true))
    }

    @Test
    fun theEveningSwitchShowsUnderALaterDateOnly() {
        assertTrue(WhenChoices.showsEveningSwitch(When.OnDate("2026-12-02"), today, forProject = false))
        assertFalse(WhenChoices.showsEveningSwitch(When.OnDate(today), today, forProject = false))
        assertFalse(WhenChoices.showsEveningSwitch(When.OnDate("2026-11-30"), today, forProject = false))
        assertFalse(WhenChoices.showsEveningSwitch(When.Anytime, today, forProject = false))
    }

    @Test
    fun todayFromTheCalendarIsPlainToday() {
        val picked = WhenChoices.picked(today, "evening", today, forProject = false)
        assertEquals(null, picked.daypart)
        assertTrue(picked.close)
        val later = WhenChoices.picked("2026-12-09", "evening", today, forProject = false)
        assertEquals("evening", later.daypart)
        assertFalse(later.close)
        assertEquals(null, WhenChoices.picked("2026-12-09", "afternoon", today, forProject = false).daypart)
    }
}
