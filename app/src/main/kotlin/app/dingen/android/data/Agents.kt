package app.dingen.android.data

import app.dingen.core.Account
import app.dingen.core.Task
import app.dingen.core.array
import app.dingen.core.asObjectOrNull
import app.dingen.core.jsonObjectOf
import app.dingen.core.string
import app.dingen.core.sync.ApiResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What an agent may reach: everything, the Inbox, or one area or project, at a level (api.md 4.1). */
data class Grant(val scope: String, val id: String?, val level: String) {
    fun toJson(): JsonObject =
        if (id == null) jsonObjectOf("scope" to JsonPrimitive(scope), "level" to JsonPrimitive(level))
        else jsonObjectOf("scope" to JsonPrimitive(scope), "id" to JsonPrimitive(id), "level" to JsonPrimitive(level))

    companion object {
        val LEVELS = listOf("read", "edit", "manage")

        fun of(obj: JsonObject): Grant? {
            val scope = obj.string("scope") ?: return null
            val level = obj.string("level")?.takeIf { it in LEVELS } ?: return null
            return Grant(scope, obj.string("id"), level)
        }
    }
}

data class Agent(
    val id: String,
    val name: String,
    val icon: String?,
    val color: String?,
    val lastUsedAt: String?,
    val tokenPrefix: String?,
    val grants: List<Grant>,
) {
    val memberId: String get() = "agent:$id"

    companion object {
        fun of(obj: JsonObject): Agent? = Agent(
            id = obj.string("id") ?: return null,
            name = obj.string("name") ?: "",
            icon = obj.string("icon"),
            color = obj.string("color"),
            lastUsedAt = obj.string("lastUsedAt"),
            tokenPrefix = obj.string("tokenPrefix"),
            grants = obj.array("grants")?.mapNotNull { it.asObjectOrNull()?.let(Grant::of) } ?: emptyList(),
        )
    }
}

/** Someone who can be an author or assignee (protocol.md 11.2). */
data class Member(val id: String, val kind: String, val name: String, val icon: String?, val color: String?)

/**
 * Where an agent reaches a task (protocol.md 10.6): an `all` grant
 * everywhere; `inbox` the tasks without a project or area; an area grant its
 * area and the projects in it; a project grant that project. The highest
 * level that applies, or null.
 */
object AgentReach {
    fun levelFor(grants: List<Grant>, task: Task, account: Account): String? {
        val projectId = task.projectId
        val areaId = if (projectId != null) account.projectsById[projectId]?.areaId else task.areaId
        // The last grant of a scope counts (api.md 4.1).
        val effective = grants.associateBy { it.scope to it.id }.values
        val levels = effective.mapNotNull { g ->
            val applies = when (g.scope) {
                "all" -> true
                "inbox" -> projectId == null && task.areaId == null
                "area" -> g.id != null && g.id == areaId
                "project" -> g.id != null && g.id == projectId
                else -> false
            }
            g.level.takeIf { applies }
        }
        return levels.maxByOrNull { Grant.LEVELS.indexOf(it) }
    }
}

/** Agents and members through api.md 4.1 and protocol.md 11.2. */
class AgentsRepository(private val repository: Repository) {
    private val _members = MutableStateFlow<List<Member>>(emptyList())
    val members: StateFlow<List<Member>> = _members.asStateFlow()
    private val _agents = MutableStateFlow<List<Agent>>(emptyList())
    val agents: StateFlow<List<Agent>> = _agents.asStateFlow()

    suspend fun refresh() {
        (repository.call("GET", "/api/members") as? ApiResult.Ok)?.let { ok ->
            _members.value = ok.value.array("members")?.mapNotNull { m ->
                val o = m.asObjectOrNull() ?: return@mapNotNull null
                Member(o.string("id") ?: return@mapNotNull null, o.string("kind") ?: "user", o.string("name") ?: "", o.string("icon"), o.string("color"))
            } ?: emptyList()
        }
        (repository.call("GET", "/api/agents") as? ApiResult.Ok)?.let { ok ->
            _agents.value = ok.value.array("agents")?.mapNotNull { it.asObjectOrNull()?.let(Agent::of) } ?: emptyList()
        }
    }

    /** Creates an agent; the result holds its token, shown only now. */
    suspend fun create(name: String, icon: String, color: String, grants: List<Grant>): ApiResult<JsonObject>? =
        repository.call(
            "POST",
            "/api/agents",
            jsonObjectOf("name" to JsonPrimitive(name), "icon" to JsonPrimitive(icon), "color" to JsonPrimitive(color), "grants" to JsonArray(grants.map { it.toJson() })),
        ).also { refresh() }

    suspend fun change(id: String, fields: JsonObject): ApiResult<JsonObject>? = repository.call("PATCH", "/api/agents/$id", fields).also { refresh() }

    suspend fun rotate(id: String): ApiResult<JsonObject>? = repository.call("POST", "/api/agents/$id/token").also { refresh() }

    suspend fun revoke(id: String): ApiResult<JsonObject>? = repository.call("DELETE", "/api/agents/$id").also { refresh() }

    fun clear() {
        _members.value = emptyList()
        _agents.value = emptyList()
    }
}
