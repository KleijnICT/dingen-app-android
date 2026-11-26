package app.dingen.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerChoiceTest {
    @Test
    fun hostedByDefault() {
        assertEquals(ServerChoice.HOSTED, ServerChoice.serverUrl(selfHosted = false, address = "https://tasks.example.com"))
    }

    @Test
    fun selfHostedUsesTheAddress() {
        assertEquals("https://tasks.example.com", ServerChoice.serverUrl(selfHosted = true, address = " https://tasks.example.com "))
    }

    @Test
    fun selfHostedWithoutAddressFallsBackToHosted() {
        assertEquals(ServerChoice.HOSTED, ServerChoice.serverUrl(selfHosted = true, address = "  "))
    }

    @Test
    fun recognisesTheHostedServer() {
        assertTrue(ServerChoice.isHosted("https://doe.dingen.app"))
        assertTrue(ServerChoice.isHosted("doe.dingen.app/"))
        assertTrue(ServerChoice.isHosted("HTTPS://Doe.Dingen.App"))
        assertFalse(ServerChoice.isHosted("http://10.0.2.2:8181"))
        assertFalse(ServerChoice.isHosted("http://doe.dingen.app"))
    }
}
