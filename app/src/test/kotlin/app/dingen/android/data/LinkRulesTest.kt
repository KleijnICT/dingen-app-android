package app.dingen.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The start-up and restart rules of a link (standalone.md §5.3, §5.4). */
class LinkRulesTest {
    @Test
    fun anUnfinishedLinkOfALocalProfileComesFirst() {
        assertEquals(Profiles.Start.RESUME_LINK, Profiles.atStart(hasSession = true, hasLocalProfile = true, hasLinkState = true))
        assertEquals(Profiles.Start.RESUME_LINK, Profiles.atStart(hasSession = false, hasLocalProfile = true, hasLinkState = true))
    }

    @Test
    fun aServerUserWithoutALocalProfileOpensAsBefore() {
        // A link state without a local profile cannot come from a link: the session opens.
        assertEquals(Profiles.Start.SERVER, Profiles.atStart(hasSession = true, hasLocalProfile = false, hasLinkState = true))
        assertEquals(Profiles.Start.SERVER, Profiles.atStart(hasSession = true, hasLocalProfile = false))
    }

    @Test
    fun signedInGoesBackImportingSendsAgainSwitchingGoesOn() {
        assertEquals(Profiles.Resume.BACK_TO_STANDALONE, Profiles.resume(LinkState.SIGNED_IN, hasSession = true))
        assertEquals(Profiles.Resume.IMPORT_AGAIN, Profiles.resume(LinkState.IMPORTING, hasSession = true))
        assertEquals(Profiles.Resume.SWITCH, Profiles.resume(LinkState.SWITCHING, hasSession = true))
        // Without the session nothing can be sent: back to stand-alone.
        assertEquals(Profiles.Resume.BACK_TO_STANDALONE, Profiles.resume(LinkState.IMPORTING, hasSession = false))
        assertEquals(Profiles.Resume.BACK_TO_STANDALONE, Profiles.resume(LinkState.SWITCHING, hasSession = false))
    }

    @Test
    fun onlyACopyLinkedToAnotherAccountOnItsOwnServerGetsNewIds() {
        val from = "https://dingen.example.org" to "01M8BQBA9TE7AVBA0ZYP8Q7000"
        assertTrue(Profiles.needsNewIds(from, "https://dingen.example.org", "01M8BQBA9TE7AVBA0ZYP8Q7999"))
        assertFalse(Profiles.needsNewIds(from, "https://dingen.example.org", from.second))
        assertFalse(Profiles.needsNewIds(from, "https://other.example.org", "01M8BQBA9TE7AVBA0ZYP8Q7999"))
        assertFalse(Profiles.needsNewIds(null, "https://dingen.example.org", "01M8BQBA9TE7AVBA0ZYP8Q7999"))
    }
}
