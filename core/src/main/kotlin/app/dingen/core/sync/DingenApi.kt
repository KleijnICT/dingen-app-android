package app.dingen.core.sync

import app.dingen.core.Change
import app.dingen.core.Cursor
import app.dingen.core.Cursors
import app.dingen.core.Protocol
import app.dingen.core.asIntOrNull
import app.dingen.core.jsonObjectOf
import app.dingen.core.obj
import app.dingen.core.parseJsonOrNull
import app.dingen.core.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.net.URLEncoder

/** Why a request did not give its answer. */
sealed interface ApiError {
    /** The server could not be reached, or did not answer in time. */
    data class Network(val cause: IOException) : ApiError

    /** The server answered with an error status. [code] is the `error` field of the body, when there is one. */
    data class Http(val status: Int, val code: String?, val body: JsonObject?) : ApiError

    /** The server answered 200 with something that is not the JSON this client expects. */
    data class Malformed(val detail: String) : ApiError
}

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data class Failed(val error: ApiError) : ApiResult<Nothing>
}

/** The answer of `GET /api/health` (protocol.md 11.1). */
data class ServerHealth(val app: String?, val version: String?, val syncProtocol: Int?, val build: String? = null)

sealed interface LoginResult {
    /** Signed in: [token] is the value of the session cookie. */
    data class SignedIn(val user: JsonObject, val token: String, val recoveryCodesLeft: Int? = null) : LoginResult

    /** The account has two-step verification: continue with [DingenApi.loginTwoStep]. */
    data class TwoStep(val challenge: String) : LoginResult
}

/**
 * The endpoints a daily-use client needs (protocol.md sections 7, 10, 11).
 * A person signs in with a session; its token travels as the cookie
 * `dingen_session` and is read from `Set-Cookie`.
 */
class DingenApi(
    private val transport: HttpTransport,
    @Volatile var sessionToken: String? = null,
) {
    private fun headers(): Map<String, String> {
        val headers = LinkedHashMap<String, String>()
        // Other endpoints ignore the protocol header, so it is sent always.
        headers[Protocol.HEADER] = Protocol.VERSION.toString()
        sessionToken?.let { headers["cookie"] = "${Protocol.SESSION_COOKIE}=$it" }
        return headers
    }

    private fun call(method: String, path: String, body: JsonObject? = null): ApiResult<Pair<JsonObject, HttpResponse>> {
        val response = try {
            transport.send(HttpRequest(method, path, headers(), body?.toString()))
        } catch (e: IOException) {
            return ApiResult.Failed(ApiError.Network(e))
        }
        val json = parseJsonOrNull(response.body) as? JsonObject
        if (response.status !in 200..299) {
            return ApiResult.Failed(ApiError.Http(response.status, json?.string("error"), json))
        }
        if (json == null) return ApiResult.Failed(ApiError.Malformed("the answer is not a JSON object"))
        return ApiResult.Ok(json to response)
    }

    private fun <A, B> ApiResult<A>.then(next: (A) -> ApiResult<B>): ApiResult<B> = when (this) {
        is ApiResult.Ok -> next(value)
        is ApiResult.Failed -> this
    }

    fun health(): ApiResult<ServerHealth> = call("GET", "/api/health").then { (json, _) ->
        ApiResult.Ok(ServerHealth(json.string("app"), json.string("version"), json["syncProtocol"].asIntOrNull(), json.string("build")))
    }

    /** The first step of signing in (protocol.md 10.2). On success the session token is kept in [sessionToken]. */
    fun login(email: String, password: String): ApiResult<LoginResult> =
        call("POST", "/api/auth/login", jsonObjectOf("email" to JsonPrimitive(email), "password" to JsonPrimitive(password)))
            .then { (json, response) ->
                val challenge = json.string("challenge")
                if (json["twoStep"] == JsonPrimitive(true) && challenge != null) {
                    ApiResult.Ok(LoginResult.TwoStep(challenge))
                } else {
                    signedIn(json, response)
                }
            }

    /** The second step: a code from the authenticator app, or a recovery code (protocol.md 10.3). */
    fun loginTwoStep(challenge: String, code: String): ApiResult<LoginResult.SignedIn> =
        call(
            "POST",
            "/api/auth/login/two-step",
            jsonObjectOf("challenge" to JsonPrimitive(challenge), "code" to JsonPrimitive(code)),
        ).then { (json, response) -> signedIn(json, response) }

    private fun signedIn(json: JsonObject, response: HttpResponse): ApiResult<LoginResult.SignedIn> {
        val user = json.obj("user") ?: return ApiResult.Failed(ApiError.Malformed("no user in the answer"))
        val token = sessionCookie(response) ?: return ApiResult.Failed(ApiError.Malformed("no session cookie in the answer"))
        sessionToken = token
        return ApiResult.Ok(LoginResult.SignedIn(user, token, json["recoveryCodesLeft"].asIntOrNull()))
    }

    /**
     * Any endpoint of api.md that answers a JSON object, with the session.
     * A 2xx answer is the object; anything else an [ApiError].
     */
    fun request(method: String, path: String, body: JsonObject? = null): ApiResult<JsonObject> =
        call(method, path, body).then { (json, _) -> ApiResult.Ok(json) }

    /** Creates an account and signs it in (api.md 5.1); the session token is kept as with [login]. */
    fun register(email: String, password: String, invite: String?): ApiResult<LoginResult.SignedIn> {
        val body = linkedMapOf<String, kotlinx.serialization.json.JsonElement>("email" to JsonPrimitive(email), "password" to JsonPrimitive(password))
        if (!invite.isNullOrBlank()) body["invite"] = JsonPrimitive(invite)
        return call("POST", "/api/auth/register", JsonObject(body)).then { (json, response) -> signedIn(json, response) }
    }

    /** Signs in as a demo account, without a password (api.md 5.3; only on a demo server). */
    fun demoSignIn(email: String): ApiResult<LoginResult.SignedIn> =
        call("POST", "/api/auth/demo/" + java.net.URLEncoder.encode(email, "UTF-8").replace("+", "%20"), JsonObject(emptyMap()))
            .then { (json, response) -> signedIn(json, response) }

    /** Who is signed in (protocol.md 10.5): the `user` object. */
    fun me(): ApiResult<JsonObject> = call("GET", "/api/auth/me").then { (json, _) ->
        json.obj("user")?.let { ApiResult.Ok(it) } ?: ApiResult.Failed(ApiError.Malformed("no user in the answer"))
    }

    /** Ends the session on the server and forgets the token. */
    fun logout(): ApiResult<Unit> {
        val result = call("POST", "/api/auth/logout").then { ApiResult.Ok(Unit) }
        sessionToken = null
        return result
    }

    fun pull(cursor: Cursor): ApiResult<JsonObject> {
        val encoded = URLEncoder.encode(Cursors.toJson(cursor).toString(), "UTF-8")
        return call("GET", "/api/sync/pull?cursor=$encoded").then { ApiResult.Ok(it.first) }
    }

    fun push(changes: List<Change>, cursor: Cursor): ApiResult<JsonObject> =
        call(
            "POST",
            "/api/sync/push",
            jsonObjectOf("changes" to JsonArray(changes.map { it.toJson() }), "cursor" to Cursors.toJson(cursor)),
        ).then { ApiResult.Ok(it.first) }

    fun snapshot(spaceId: String? = null): ApiResult<JsonObject> {
        val query = spaceId?.let { "?space=" + URLEncoder.encode(it, "UTF-8") } ?: ""
        return call("GET", "/api/sync/snapshot$query").then { ApiResult.Ok(it.first) }
    }

    companion object {
        /** The value of the session cookie in the `Set-Cookie` headers of an answer, or null. */
        fun sessionCookie(response: HttpResponse): String? {
            val prefix = Protocol.SESSION_COOKIE + "="
            for (header in response.headers["set-cookie"] ?: emptyList()) {
                // One header holds one cookie: `name=value; attribute; ...`.
                val pair = header.substringBefore(';').trim()
                if (pair.startsWith(prefix)) {
                    val value = pair.removePrefix(prefix)
                    if (value.isNotEmpty()) return value
                }
            }
            return null
        }
    }
}
