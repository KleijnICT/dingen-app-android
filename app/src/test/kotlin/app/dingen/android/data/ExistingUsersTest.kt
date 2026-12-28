package app.dingen.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stand-alone must change nothing for someone who uses a server: their
 * session, its key in the Keystore, and their replica stay as they were.
 */
class ExistingUsersTest {
    @Test
    fun aServerSessionAlwaysOpensFirstAndNoLocalProfileIsMade() {
        assertEquals(Profiles.Start.SERVER, Profiles.atStart(hasSession = true, hasLocalProfile = false))
        assertEquals(Profiles.Start.SERVER, Profiles.atStart(hasSession = true, hasLocalProfile = true))
        assertEquals(Profiles.Start.LOCAL, Profiles.atStart(hasSession = false, hasLocalProfile = true))
        // Nobody chose "Use without a server": the first screen, as before.
        assertEquals(Profiles.Start.NONE, Profiles.atStart(hasSession = false, hasLocalProfile = false))
    }

    @Test
    fun theReplicaOfAServerUserKeepsItsFileName() {
        // The name every earlier version gave this replica: the data must not move.
        assertEquals("replica-9fb1af27c40df5b33c5f0e50.db", replicaFileName("https://dingen.example.org", "01M8BQBA9TE7AVBA0ZYP8Q7000"))
    }

    @Test
    fun theLocalProfileHasAFileAndAReplicaOfItsOwn() {
        assertNotEquals(SessionStore.PREFS, LocalProfileStore.PREFS)
        assertEquals("session", SessionStore.PREFS)
        val profile = LocalProfile("01M8BQBA9TE7AVBA0ZYP8Q7001", "01M8BQBA9TE7AVBA0ZYP8Q7002")
        val session = profile.session()
        assertTrue(session.local)
        assertEquals("replica-3ce53d45e53dd41d68136ee7.db", replicaFileName(session.serverUrl, session.userId))
        // A local address is never a URL a client could reach.
        assertFalse(session.serverUrl.startsWith("http"))
    }

    @Test
    fun aSessionFromAServerIsNotLocal() {
        assertFalse(Session("https://dingen.example.org", "u", "e@example.org").local)
    }

    @Test
    fun localIdsAreUlidsMadeOnTheDevice() {
        val a = LocalProfile.create()
        val b = LocalProfile.create()
        assertTrue(app.dingen.core.Ids.isUlid(a.userId) && app.dingen.core.Ids.isUlid(a.spaceId))
        assertNotEquals(a.userId, a.spaceId)
        assertNotEquals(a, b)
    }
}
