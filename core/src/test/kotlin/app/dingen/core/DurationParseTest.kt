package app.dingen.core

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationParseTest {
    @Test
    fun readsTheFormsTheWebAppReads() {
        val cases = mapOf(
            "45" to 45, "45m" to 45, "45 min" to 45, "1u30" to 90, "1h30" to 90, "1H30m" to 90,
            "2u" to 120, "1:30" to 90, "1,5u" to 90, "1.5h" to 90, " 10 " to 10, "1440" to 1440,
        )
        for ((text, minutes) in cases) assertEquals(text, minutes, Durations.parse(text))
    }

    @Test
    fun refusesWhatIsNoDuration() {
        for (text in listOf("", "0", "1441", "abc", "1:2:3", "-5", "25h")) assertEquals(text, null, Durations.parse(text))
    }
}
