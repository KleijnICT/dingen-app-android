package app.dingen.android.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionsTest {
    @Test
    fun stepsFollowTheAndroidVersion() {
        val all = listOf(Permissions.Step.NOTIFICATIONS, Permissions.Step.EXACT_ALARMS, Permissions.Step.BATTERY)
        assertEquals(all, Permissions.steps(36))
        assertEquals(listOf(Permissions.Step.EXACT_ALARMS, Permissions.Step.BATTERY), Permissions.steps(31))
        assertEquals(listOf(Permissions.Step.BATTERY), Permissions.steps(26))
    }
}
