package app.dingen.android.data

import app.dingen.core.sync.ApiError
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * "Request an invitation" on the sign-in screen (api.md 5.5): what is
 * offered, what is sent and what a refusal means. Pure, so it can be tested.
 */
object InvitationRequest {
    /** The server's limits, after trimming. */
    const val EMAIL_MAX = 254
    const val NAME_MAX = 100
    const val MESSAGE_MAX = 500

    /** A refusal the sign-in screen has its own words for. */
    const val LIMITED = "request_limited"
    const val UNAVAILABLE = "request_unavailable"
    const val FAILED = "request_failed"
    const val INVALID = "request_invalid"

    /** Does the sign-in screen offer it? Only when the server's status says so (protocol.md 10.5). */
    fun offered(status: JsonObject?): Boolean = flag(status, "invitationRequest")

    /** "Forgot password?" is offered only when the status has `passwordReset: true` (api.md 5.2). */
    fun resetOffered(status: JsonObject?): Boolean = flag(status, "passwordReset")

    /** "Register" is offered when anyone may make an account, or with an invitation (api.md 5.1). */
    fun registerOffered(status: JsonObject?): Boolean =
        flag(status, "registrationOpen") || (status?.get("registration") as? JsonPrimitive)?.takeIf { it.isString }?.content == "invite"

    private fun flag(status: JsonObject?, name: String): Boolean =
        (status?.get(name) as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true

    /** What the name field keeps of what is typed or pasted: one line, at most [NAME_MAX]. */
    fun nameInput(typed: String): String = typed.replace(Regex("[\\r\\n]+"), " ").take(NAME_MAX)

    /** The body of `POST /api/auth/invitation-request`: trimmed, empty fields left out. */
    fun body(email: String, name: String, message: String): JsonObject = JsonObject(
        buildMap {
            put("email", JsonPrimitive(email.trim()))
            name.trim().takeIf { it.isNotEmpty() }?.let { put("name", JsonPrimitive(it)) }
            message.trim().takeIf { it.isNotEmpty() }?.let { put("message", JsonPrimitive(it)) }
        },
    )

    /** The code the sign-in screen shows for a refused request. */
    fun errorCode(error: ApiError): String = when (error) {
        is ApiError.Network -> "network"
        is ApiError.Malformed -> "unexpected"
        is ApiError.Http -> when {
            error.status == 429 -> LIMITED
            error.status == 404 -> UNAVAILABLE
            error.code == "mail_failed" -> FAILED
            error.code == "invalid_body" -> INVALID
            else -> error.code ?: "unexpected"
        }
    }

    /**
     * The body of `PUT /api/admin/invitation-request`: the address trimmed,
     * `null` when empty (that turns it off), and the language of the mails.
     */
    fun adminBody(address: String, language: String): JsonObject = JsonObject(
        mapOf(
            "address" to (address.trim().takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) } ?: JsonNull),
            "language" to JsonPrimitive(language),
        ),
    )
}
