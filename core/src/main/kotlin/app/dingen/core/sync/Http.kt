package app.dingen.core.sync

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

data class HttpRequest(
    val method: String,
    /** Path and query below the server address, starting with `/`. */
    val path: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
)

data class HttpResponse(
    val status: Int,
    /** Header names in lower case. */
    val headers: Map<String, List<String>>,
    val body: String,
)

/** Sends one request. Throws [IOException] when the server cannot be reached. */
fun interface HttpTransport {
    @Throws(IOException::class)
    fun send(request: HttpRequest): HttpResponse
}

/** Plain HTTP with the JDK's own client, which exists on the JVM and on Android alike. */
class UrlConnectionTransport(
    serverUrl: String,
    private val connectTimeoutMillis: Int = 15_000,
    private val readTimeoutMillis: Int = 30_000,
) : HttpTransport {
    val baseUrl: String = normalizeServerUrl(serverUrl)

    override fun send(request: HttpRequest): HttpResponse {
        val connection = URI(baseUrl + request.path).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = request.method
            connection.connectTimeout = connectTimeoutMillis
            connection.readTimeout = readTimeoutMillis
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("accept", "application/json")
            for ((name, value) in request.headers) connection.setRequestProperty(name, value)
            if (request.body != null) {
                val bytes = request.body.toByteArray(Charsets.UTF_8)
                connection.doOutput = true
                connection.setRequestProperty("content-type", "application/json")
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val body = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            val headers = HashMap<String, List<String>>()
            for ((name, values) in connection.headerFields) {
                if (name != null) headers[name.lowercase()] = values
            }
            return HttpResponse(status, headers, body)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /** A server address as typed by the user: no trailing slash, `https://` when no scheme is given. */
        fun normalizeServerUrl(input: String): String {
            var url = input.trim().trimEnd('/')
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                url = "https://$url"
            }
            return url
        }
    }
}
