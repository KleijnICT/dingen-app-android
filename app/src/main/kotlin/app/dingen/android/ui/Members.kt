package app.dingen.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.dingen.android.DingenApplication
import app.dingen.android.R
import app.dingen.android.data.Agent
import app.dingen.android.data.Grant
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.android.ui.theme.Space
import app.dingen.android.ui.theme.Type
import app.dingen.core.array
import app.dingen.core.asObjectOrNull
import app.dingen.core.jsonObjectOf
import app.dingen.core.string
import app.dingen.core.sync.ApiResult
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray

/**
 * Members of a project or area (the web app's Members panel): who can reach
 * it at which level (`GET /api/access`), an agent's level changed here by
 * changing its grant for this place (api.md 4.2), and agents added.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MembersSheet(type: String, id: String, snapshot: Snapshot, onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as DingenApplication
    val repository = app.repository
    val agentsRepo = app.agents
    val agents by agentsRepo.agents.collectAsStateWithLifecycle()
    val session by repository.session.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var access by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    val colors = DingenTheme.colors

    suspend fun load() {
        agentsRepo.refresh()
        val result = repository.call("GET", "/api/access?type=$type&id=$id")
        if (result is ApiResult.Ok) {
            access = result.value.array("members")?.mapNotNull { m ->
                val o = m.asObjectOrNull() ?: return@mapNotNull null
                (o.string("member") ?: return@mapNotNull null) to (o.string("level") ?: "read")
            } ?: emptyList()
        } else {
            error = errorCode(result)
        }
    }
    LaunchedEffect(type, id) { load() }

    fun setGrants(agent: Agent, grants: List<Grant>) {
        scope.launch {
            val result = agentsRepo.change(agent.id, jsonObjectOf("grants" to JsonArray(grants.map { it.toJson() })))
            if (result !is ApiResult.Ok) error = errorCode(result)
            load()
        }
    }

    Sheet(stringResource(R.string.members_title), onDismiss) {
        error?.let { Text(apiErrorText(it), style = Type.sm, color = colors.red, modifier = Modifier.padding(horizontal = Space.s5)) }
        for ((member, level) in access) {
            val agent = agents.firstOrNull { it.memberId == member }
            Column(Modifier.fillMaxWidth().padding(horizontal = Space.s5, vertical = Space.s2)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    agent?.let { a -> areaIcon(a.icon)?.let { Icon(it, contentDescription = null, tint = colors.area[a.color] ?: colors.muted, modifier = Modifier.size(20.dp).padding(end = Space.s1)) } }
                    val name = when {
                        member == session?.userId?.let { "user:$it" } -> stringResource(R.string.members_you, session?.email ?: "")
                        agent != null -> agent.name
                        else -> member
                    }
                    Text(name, style = Type.md, color = colors.fg, modifier = Modifier.weight(1f))
                    if (agent == null) Text(levelName(level), style = Type.sm, color = colors.muted)
                }
                if (agent != null) {
                    val direct = agent.grants.lastOrNull { it.scope == type && it.id == id }
                    if (direct == null) {
                        // Reached through a wider grant: change that one in Settings → Agents.
                        val via = agent.grants.firstOrNull { it.scope == "all" }?.let { stringResource(R.string.agents_scope_all) }
                            ?: snapshot.account.projectsById[id]?.areaId?.let { snapshot.account.areasById[it]?.title }
                        Text(listOfNotNull(levelName(level), via?.let { stringResource(R.string.members_via, it) }).joinToString(" · "), style = Type.sm, color = colors.muted)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
                            for (l in Grant.LEVELS) {
                                FilterChip(selected = direct.level == l, onClick = {
                                    setGrants(agent, agent.grants.filter { it != direct } + direct.copy(level = l))
                                }, label = { Text(levelName(l)) })
                            }
                            TextButton(onClick = { setGrants(agent, agent.grants.filter { it != direct }) }) {
                                Text(stringResource(R.string.members_remove), color = colors.red)
                            }
                        }
                    }
                }
            }
        }
        val others = agents.filter { a -> access.none { it.first == a.memberId } }
        if (agents.isEmpty()) {
            Text(stringResource(R.string.members_no_agents), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.s5, vertical = Space.s2))
        } else if (others.isNotEmpty()) {
            SheetRow(stringResource(R.string.members_add_agent), { adding = !adding })
            if (adding) {
                for (agent in others) {
                    SheetRow(agent.name, {
                        adding = false
                        setGrants(agent, agent.grants + Grant(type, id, "read"))
                    }, indent = 1)
                }
            }
        }
    }
}
