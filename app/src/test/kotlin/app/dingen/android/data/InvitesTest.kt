package app.dingen.android.data

import org.junit.Assert.assertEquals
import org.junit.Test

class InvitesTest {
    @Test
    fun readsTheSecretFromALinkOrTakesItAsItIs() {
        assertEquals("fo7hE_eLn5cd", Invites.secretOf("https://dingen.example.com/?invite=fo7hE_eLn5cd"))
        assertEquals("fo7hE_eLn5cd", Invites.secretOf("  fo7hE_eLn5cd "))
        assertEquals("abc", Invites.secretOf("https://x.org/?a=1&invite=abc"))
        assertEquals(null, Invites.secretOf("https://x.org/?a=1"))
        assertEquals(null, Invites.secretOf(""))
        assertEquals("https://x.org/?invite=s", Invites.linkFor("https://x.org/", "s"))
    }
}
