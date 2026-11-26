package app.dingen.android.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DevicePrefsTest {
    @Test
    fun durationFiltersPerList() {
        var raw = ""
        raw = DevicePrefs.writeDurationFilter(raw, "today", 15)
        raw = DevicePrefs.writeDurationFilter(raw, "anytime", 30)
        assertEquals("today:15,anytime:30", raw)
        assertEquals(15, DevicePrefs.readDurationFilter(raw, "today"))
        raw = DevicePrefs.writeDurationFilter(raw, "today", null)
        assertEquals("anytime:30", raw)
        assertEquals(null, DevicePrefs.readDurationFilter(raw, "today"))
        assertEquals(null, DevicePrefs.readDurationFilter("today:x", "today"))
    }
}
