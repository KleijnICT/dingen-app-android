package app.dingen.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodaySeenTest {
    @Test
    fun theLaterDayCounts() {
        assertEquals("2026-12-22", TodaySeen.later("2026-12-22", "2026-12-20"))
        assertEquals("2026-12-22", TodaySeen.later(null, "2026-12-22"))
        assertEquals("2026-12-22", TodaySeen.later("2026-12-22", null))
        assertNull(TodaySeen.later(null, null))
    }

    @Test
    fun aDismissalOfflineIsSentWhenTheServerHasAnEarlierDay() {
        assertTrue(TodaySeen.shouldSend("2026-12-22", null))
        assertTrue(TodaySeen.shouldSend("2026-12-22", "2026-12-21"))
    }

    @Test
    fun aLateRetryNeverTakesBackALaterDismissal() {
        assertFalse(TodaySeen.shouldSend("2026-12-22", "2026-12-22"))
        assertFalse(TodaySeen.shouldSend("2026-12-22", "2026-12-24"))
        assertFalse(TodaySeen.shouldSend(null, "2026-12-24"))
    }
}
