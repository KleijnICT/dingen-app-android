package app.dingen.android.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings stand-alone (standalone.md §3): what needs a server is not shown. */
class StandaloneSettingsTest {
    private fun shows(adminOnly: Boolean = false, needsServer: Boolean = false, isAdmin: Boolean = false, standalone: Boolean = false) =
        SettingsSection.shows(adminOnly, needsServer, isAdmin, standalone)

    @Test
    fun withAServerEverySectionShowsAsBefore() {
        assertTrue(shows())
        assertTrue(shows(needsServer = true))
        assertTrue(shows(adminOnly = true, needsServer = true, isAdmin = true))
        assertFalse(shows(adminOnly = true, needsServer = true, isAdmin = false))
    }

    @Test
    fun standAloneHidesWhatNeedsAServer() {
        assertTrue(shows(standalone = true))
        assertFalse(shows(needsServer = true, standalone = true))
        assertFalse(shows(adminOnly = true, needsServer = true, isAdmin = true, standalone = true))
    }
}
