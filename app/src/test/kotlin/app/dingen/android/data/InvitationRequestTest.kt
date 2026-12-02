package app.dingen.android.data

import app.dingen.core.sync.ApiError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class InvitationRequestTest {
    private fun json(text: String) = Json.parseToJsonElement(text) as JsonObject

    @Test
    fun forgotPasswordOnlyWhenTheStatusSaysSo() {
        assertTrue(InvitationRequest.resetOffered(json("""{"hasUsers":true,"registration":"closed","passwordReset":true}""")))
        // A server without outgoing mail leaves the field out.
        assertFalse(InvitationRequest.resetOffered(json("""{"hasUsers":true,"registrationOpen":false,"registration":"closed"}""")))
        assertFalse(InvitationRequest.resetOffered(json("""{"passwordReset":false}""")))
        assertFalse(InvitationRequest.resetOffered(json("""{"passwordReset":"true"}""")))
        assertFalse(InvitationRequest.resetOffered(null))
    }

    @Test
    fun registerOnlyWhenOpenOrByInvitation() {
        assertTrue(InvitationRequest.registerOffered(json("""{"hasUsers":false,"registrationOpen":true,"registration":"closed"}""")))
        assertTrue(InvitationRequest.registerOffered(json("""{"hasUsers":true,"registrationOpen":false,"registration":"invite"}""")))
        assertFalse(InvitationRequest.registerOffered(json("""{"hasUsers":true,"registrationOpen":false,"registration":"closed"}""")))
        assertFalse(InvitationRequest.registerOffered(null))
    }

    @Test
    fun offeredOnlyWhenTheStatusSaysSo() {
        assertTrue(InvitationRequest.offered(json("""{"hasUsers":true,"registration":"invite","invitationRequest":true}""")))
        assertFalse(InvitationRequest.offered(json("""{"hasUsers":true,"registration":"invite"}""")))
        assertFalse(InvitationRequest.offered(json("""{"invitationRequest":false}""")))
        assertFalse(InvitationRequest.offered(json("""{"invitationRequest":"true"}""")))
        assertFalse(InvitationRequest.offered(json("""{"invitationRequest":null}""")))
        // The server could not be reached.
        assertFalse(InvitationRequest.offered(null))
    }

    @Test
    fun theBodyIsTrimmedAndLeavesOutEmptyFields() {
        assertEquals(
            json("""{"email":"cas@example.com","name":"Cas de Vries","message":"I am your neighbour.\nSee you."}"""),
            InvitationRequest.body(" cas@example.com ", "  Cas de Vries ", "\nI am your neighbour.\nSee you.  "),
        )
        assertEquals(json("""{"email":"cas@example.com"}"""), InvitationRequest.body("cas@example.com", "", ""))
        assertEquals(json("""{"email":"cas@example.com"}"""), InvitationRequest.body("cas@example.com", "   ", " \n "))
        assertEquals(json("""{"email":"cas@example.com","message":"Hi"}"""), InvitationRequest.body("cas@example.com", "", "Hi"))
    }

    @Test
    fun theNameIsOneLineOfAtMostAHundredCharacters() {
        assertEquals("Cas de Vries", InvitationRequest.nameInput("Cas\nde\r\nVries"))
        assertEquals(100, InvitationRequest.nameInput("x".repeat(140)).length)
    }

    @Test
    fun everyRefusalHasItsOwnCode() {
        fun http(status: Int, code: String?) = InvitationRequest.errorCode(ApiError.Http(status, code, null))
        assertEquals(InvitationRequest.UNAVAILABLE, http(404, "not_found"))
        assertEquals(InvitationRequest.INVALID, http(400, "invalid_body"))
        assertEquals(InvitationRequest.LIMITED, http(429, "too_many_attempts"))
        assertEquals(InvitationRequest.FAILED, http(502, "mail_failed"))
        // An older server has no such route and answers 404 without a body.
        assertEquals(InvitationRequest.UNAVAILABLE, http(404, null))
        assertEquals("unexpected", http(500, null))
        assertEquals("network", InvitationRequest.errorCode(ApiError.Network(IOException("down"))))
    }

    @Test
    fun theAdministratorsAddressIsTrimmedAndEmptyTurnsItOff() {
        assertEquals(json("""{"address":"invites@example.com","language":"nl"}"""), InvitationRequest.adminBody(" invites@example.com ", "nl"))
        assertEquals(JsonNull, InvitationRequest.adminBody("  ", "en")["address"])
    }
}
