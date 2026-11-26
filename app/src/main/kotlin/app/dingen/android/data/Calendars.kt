package app.dingen.android.data

import android.content.Context
import app.dingen.core.CalendarEvent
import app.dingen.core.Dates
import app.dingen.core.array
import app.dingen.core.asObjectOrNull
import app.dingen.core.asStringOrNull
import app.dingen.core.jsonObjectOf
import app.dingen.core.parseJsonOrNull
import app.dingen.core.string
import app.dingen.core.sync.ApiError
import app.dingen.core.sync.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.time.LocalDate

/** A calendar (an ICS feed the server reads for the user, api.md 2.2). */
data class CalendarInfo(val id: String, val name: String, val color: String?, val areaId: String?, val host: String?)

/** The events of the coming days as the server last gave them. */
data class CalendarDays(
    val from: String,
    val to: String,
    val timezone: String?,
    val calendars: List<CalendarInfo>,
    val events: List<CalendarEvent>,
    val failed: List<String>,
) {
    companion object {
        val EMPTY = CalendarDays("", "", null, emptyList(), emptyList(), emptyList())

        fun parse(json: JsonObject, from: String, to: String): CalendarDays = CalendarDays(
            from = from,
            to = to,
            timezone = json.string("timezone"),
            calendars = json.array("calendars")?.mapNotNull { it.asObjectOrNull()?.let(::calendarOf) } ?: emptyList(),
            events = json.array("events")?.mapNotNull { it.asObjectOrNull()?.let { e -> CalendarEvent.of(e) } } ?: emptyList(),
            failed = json.array("failed")?.mapNotNull { it.asStringOrNull() } ?: emptyList(),
        )

        fun calendarOf(obj: JsonObject): CalendarInfo? = CalendarInfo(
            id = obj.string("id") ?: return null,
            name = obj.string("name") ?: "",
            color = obj.string("color"),
            areaId = obj.string("areaId"),
            host = obj.string("host"),
        )
    }
}

/**
 * Calendar events and the user's calendars, through the endpoints of
 * api.md 2.2. As the web app does: today and the next 14 days, again every
 * 15 minutes (70 seconds after an answer with failed feeds), on a new day
 * and when the app comes back; the last answer is kept on the device to
 * show offline.
 */
class Calendars(private val context: Context, private val repository: Repository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _days = MutableStateFlow(CalendarDays.EMPTY)
    val days: StateFlow<CalendarDays> = _days.asStateFlow()
    private var loop: Job? = null
    private var cacheFor: String? = null

    private fun cacheFile(userId: String) = File(context.filesDir, "calendar-$userId.json")

    /** Starts refreshing while the app is in view; [stop] ends it. */
    fun start() {
        val userId = repository.session.value?.userId ?: return
        if (cacheFor != userId) {
            cacheFor = userId
            _days.value = readCache(userId)
        }
        loop?.cancel()
        loop = scope.launch {
            while (isActive) {
                val answer = refresh()
                delay(if (answer?.failed?.isNotEmpty() == true) 70_000L else 15 * 60_000L)
            }
        }
    }

    fun stop() {
        loop?.cancel()
        loop = null
    }

    /** Forgets everything of the account that signed out. */
    fun clear() {
        stop()
        cacheFor?.let { cacheFile(it).delete() }
        cacheFor = null
        _days.value = CalendarDays.EMPTY
    }

    suspend fun refresh(): CalendarDays? {
        val userId = repository.session.value?.userId ?: return null
        val from = LocalDate.now().toString()
        val to = Dates.addDays(from, 14)
        val result = repository.call("GET", "/api/calendars/events?from=$from&to=$to") ?: return null
        if (result !is ApiResult.Ok) return null
        val days = CalendarDays.parse(result.value, from, to)
        _days.value = days
        runCatching { cacheFile(userId).writeText(result.value.toString()) }
        return days
    }

    private fun readCache(userId: String): CalendarDays {
        val file = cacheFile(userId)
        if (!file.exists()) return CalendarDays.EMPTY
        val json = runCatching { parseJsonOrNull(file.readText()) as? JsonObject }.getOrNull() ?: return CalendarDays.EMPTY
        return CalendarDays.parse(json, "", "")
    }

    // --- Managing calendars --------------------------------------------------------

    /** The calendars with their hosts (`GET /api/calendars`). */
    suspend fun list(): Result<List<CalendarInfo>> {
        val result = repository.call("GET", "/api/calendars") ?: return Result.failure(CalendarError("unauthorized"))
        return when (result) {
            is ApiResult.Ok -> Result.success(result.value.array("calendars")?.mapNotNull { it.asObjectOrNull()?.let(CalendarDays::calendarOf) } ?: emptyList())
            is ApiResult.Failed -> Result.failure(CalendarError.of(result.error))
        }
    }

    suspend fun add(name: String, url: String, color: String?, areaId: String?): Result<Unit> =
        write("POST", "/api/calendars", jsonObjectOf("name" to JsonPrimitive(name), "url" to JsonPrimitive(url), "color" to str(color), "areaId" to str(areaId)))

    suspend fun change(id: String, fields: JsonObject): Result<Unit> = write("PATCH", "/api/calendars/$id", fields)

    suspend fun remove(id: String): Result<Unit> = write("DELETE", "/api/calendars/$id", null)

    private fun str(value: String?): JsonElement = value?.let { JsonPrimitive(it) } ?: JsonNull

    private suspend fun write(method: String, path: String, body: JsonObject?): Result<Unit> {
        val result = repository.call(method, path, body) ?: return Result.failure(CalendarError("unauthorized"))
        return when (result) {
            is ApiResult.Ok -> {
                refresh()
                Result.success(Unit)
            }
            is ApiResult.Failed -> Result.failure(CalendarError.of(result.error))
        }
    }
}

/** An error code of api.md section 7, or `network` when the server could not be reached. */
class CalendarError(val code: String) : Exception(code) {
    companion object {
        fun of(error: ApiError): CalendarError = when (error) {
            is ApiError.Network -> CalendarError("network")
            is ApiError.Http -> CalendarError(error.code ?: "http_${error.status}")
            is ApiError.Malformed -> CalendarError("unexpected")
        }
    }
}
