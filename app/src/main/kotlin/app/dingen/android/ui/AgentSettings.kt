package app.dingen.android.ui

import android.content.ClipData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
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
import app.dingen.core.jsonObjectOf
import app.dingen.core.string
import app.dingen.core.sync.ApiResult
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** The name of a grant's scope: Everything, Inbox, or the area or project. */
@Composable
fun scopeName(grant: Grant, snapshot: Snapshot): String = when (grant.scope) {
    "all" -> stringResource(R.string.agents_scope_all)
    "inbox" -> stringResource(R.string.list_inbox)
    "area" -> snapshot.account.areasById[grant.id]?.takeIf { !it.deleted }?.title ?: stringResource(R.string.agents_scope_gone)
    else -> snapshot.account.projectsById[grant.id]?.takeIf { !it.deleted }?.title ?: stringResource(R.string.agents_scope_gone)
}

@Composable
fun levelName(level: String): String = stringResource(
    when (level) {
        "manage" -> R.string.agents_level_manage
        "edit" -> R.string.agents_level_edit
        else -> R.string.agents_level_read
    },
)

/**
 * Agents (api.md 4.1): assistants and apps that work in the account with a
 * token. Create one with a name, look and access; its token is shown once.
 * Edit, make a new token or revoke it.
 */
@Composable
fun AgentSettings(snapshot: Snapshot) {
    val app = LocalContext.current.applicationContext as DingenApplication
    val agentsRepo = app.agents
    val agents by agentsRepo.agents.collectAsStateWithLifecycle()
    val session by app.repository.session.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Agent?>(null) }
    var creating by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf<Pair<String, String>?>(null) }
    var confirm by remember { mutableStateOf<Pair<String, Agent>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val colors = DingenTheme.colors
    LaunchedEffect(Unit) { agentsRepo.refresh() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(stringResource(R.string.settings_agents))
        Text(stringResource(R.string.agents_intro), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX))
        Text(
            stringResource(R.string.agents_mcp_help, (session?.serverUrl ?: "") + "/mcp"),
            style = Type.sm,
            color = colors.muted,
            modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s2),
        )
        error?.let { Text(apiErrorText(it), style = Type.sm, color = colors.red, modifier = Modifier.padding(horizontal = Space.rowX)) }
        if (agents.isEmpty()) Text(stringResource(R.string.agents_none), style = Type.md, color = colors.muted, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s3))
        for (agent in agents) {
            Row(
                Modifier.fillMaxWidth().clickable { editing = agent }.heightIn(min = 56.dp).padding(horizontal = Space.rowX).testTag("agent-row"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val icon = areaIcon(agent.icon)
                if (icon != null) Icon(icon, contentDescription = null, tint = colors.area[agent.color] ?: colors.muted)
                Spacer(Modifier.width(Space.rowGap))
                Column(Modifier.weight(1f)) {
                    Text(agent.name, style = Type.md, color = colors.fg)
                    val used = agent.lastUsedAt?.let { localDateOf(it) }?.let { stringResource(R.string.agents_last_used, formatDate(it, snapshot.today)) }
                        ?: stringResource(R.string.agents_unused)
                    Text(listOfNotNull(agent.tokenPrefix?.let { "$it…" }, used).joinToString(" · "), style = Type.xs, color = colors.muted)
                }
            }
        }
        Button(onClick = { creating = true }, modifier = Modifier.padding(horizontal = Space.rowX, vertical = Space.s3).testTag("agent-new")) {
            Text(stringResource(R.string.agents_new))
        }
    }

    if (creating || editing != null) {
        val agent = editing
        AgentEditor(agent, snapshot, onSave = { name, icon, color, grants ->
            scope.launch {
                error = null
                if (agent == null) {
                    val result = agentsRepo.create(name, icon, color, grants)
                    if (result is ApiResult.Ok) {
                        creating = false
                        token = name to (result.value.string("token") ?: "")
                    } else {
                        error = errorCode(result)
                    }
                } else {
                    val result = agentsRepo.change(
                        agent.id,
                        jsonObjectOf("name" to JsonPrimitive(name), "icon" to JsonPrimitive(icon), "color" to JsonPrimitive(color), "grants" to JsonArray(grants.map { it.toJson() })),
                    )
                    if (result is ApiResult.Ok) editing = null else error = errorCode(result)
                }
            }
        }, onRotate = agent?.let { a -> { confirm = "rotate" to a } }, onRevoke = agent?.let { a -> { confirm = "revoke" to a } }, onDismiss = {
            creating = false
            editing = null
        })
    }
    confirm?.let { (what, agent) ->
        ConfirmDialog(
            stringResource(if (what == "rotate") R.string.agents_rotate_question else R.string.agents_revoke_question, agent.name),
            null,
            stringResource(if (what == "rotate") R.string.agents_rotate else R.string.agents_revoke),
            onConfirm = {
                editing = null
                scope.launch {
                    val result = if (what == "rotate") agentsRepo.rotate(agent.id) else agentsRepo.revoke(agent.id)
                    if (result is ApiResult.Ok) {
                        if (what == "rotate") token = agent.name to (result.value.string("token") ?: "")
                    } else {
                        error = errorCode(result)
                    }
                }
            },
            onDismiss = { confirm = null },
        )
    }
    token?.let { (name, value) -> TokenDialog(name, value, onDismiss = { token = null }) }
}

/** The token of an agent, shown once, with a copy button. */
@Composable
private fun TokenDialog(name: String, token: String, onDismiss: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.agents_token_reveal, name)) },
        text = {
            SelectionContainer {
                Text(token, style = Type.sm.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.testTag("agent-token"))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("agent-token-done")) { Text(stringResource(R.string.done)) } },
        dismissButton = {
            TextButton(onClick = {
                scope.launch { clipboard.setClipEntry(ClipData.newPlainText("Dingen", token).toClipEntry()) }
                copied = true
            }) { Text(stringResource(if (copied) R.string.two_step_copied else R.string.agents_token_copy)) }
        },
    )
}

/** Name, icon and colour, and the grants: Everything, Inbox, areas and projects, each at a level. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgentEditor(
    agent: Agent?,
    snapshot: Snapshot,
    onSave: (String, String, String, List<Grant>) -> Unit,
    onRotate: (() -> Unit)?,
    onRevoke: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember(agent?.id) { mutableStateOf(agent?.name ?: "") }
    var icon by remember(agent?.id) { mutableStateOf(agent?.icon ?: "bot") }
    var color by remember(agent?.id) { mutableStateOf(agent?.color ?: "purple") }
    var grants by remember(agent?.id) { mutableStateOf(agent?.grants ?: emptyList()) }
    var adding by remember { mutableStateOf(false) }
    var look by remember { mutableStateOf(false) }
    val colors = DingenTheme.colors
    Sheet(stringResource(if (agent == null) R.string.agents_new else R.string.agents_edit_title), onDismiss) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(100) },
            label = { Text(stringResource(R.string.agents_name)) },
            placeholder = { Text(stringResource(R.string.agents_name_placeholder)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.s5).testTag("agent-name"),
        )
        SheetRow(stringResource(R.string.agents_look), { look = true }, leading = {
            areaIcon(icon)?.let { Icon(it, contentDescription = null, tint = colors.area[color] ?: colors.muted) }
        })
        Text(stringResource(R.string.agents_access), style = Type.section, color = colors.muted, modifier = Modifier.padding(horizontal = Space.s5, vertical = Space.s2))
        Text(stringResource(R.string.agents_access_help), style = Type.xs, color = colors.muted, modifier = Modifier.padding(horizontal = Space.s5))
        if (grants.isEmpty()) Text(stringResource(R.string.agents_no_access), style = Type.sm, color = colors.muted, modifier = Modifier.padding(horizontal = Space.s5, vertical = Space.s2))
        for (grant in grants) {
            Column(Modifier.padding(horizontal = Space.s5, vertical = Space.s1)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(scopeName(grant, snapshot), style = Type.md, color = colors.fg, modifier = Modifier.weight(1f))
                    IconButton(onClick = { grants = grants - grant }) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.agents_remove_scope, scopeName(grant, snapshot)), tint = colors.muted)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
                    for (level in Grant.LEVELS) {
                        FilterChip(selected = grant.level == level, onClick = {
                            grants = grants.map { if (it == grant) it.copy(level = level) else it }
                        }, label = { Text(levelName(level)) })
                    }
                }
            }
        }
        SheetRow(stringResource(R.string.agents_add_scope), { adding = true }, modifier = Modifier.testTag("agent-add-scope"))
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.s3), horizontalArrangement = Arrangement.End) {
            if (onRevoke != null) TextButton(onClick = onRevoke) { Text(stringResource(R.string.agents_revoke), color = colors.red) }
            if (onRotate != null) TextButton(onClick = onRotate, modifier = Modifier.testTag("agent-rotate")) { Text(stringResource(R.string.agents_rotate)) }
            Spacer(Modifier.weight(1f))
            Button(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), icon, color, grants) }, modifier = Modifier.testTag("agent-save")) {
                Text(stringResource(if (agent == null) R.string.agents_create else R.string.save))
            }
        }
    }
    if (adding) {
        Sheet(stringResource(R.string.agents_add_scope), onDismiss = { adding = false }) {
            fun add(g: Grant) {
                // The last grant of a scope counts, so a new one replaces it.
                grants = grants.filter { it.scope != g.scope || it.id != g.id } + g
                adding = false
            }
            SheetRow(stringResource(R.string.agents_scope_all), { add(Grant("all", null, "read")) })
            SheetRow(stringResource(R.string.list_inbox), { add(Grant("inbox", null, "read")) })
            for (area in snapshot.containers.areas) {
                SheetRow(area.title.ifBlank { stringResource(R.string.untitled) }, { add(Grant("area", area.id, "read")) },
                    leading = { AreaMark(area, colors.area[area.color] ?: colors.muted, 18.dp) })
                for (project in snapshot.containers.projectsByArea[area.id].orEmpty()) {
                    SheetRow(project.title.ifBlank { stringResource(R.string.untitled) }, { add(Grant("project", project.id, "read")) }, indent = 1)
                }
            }
            for (project in snapshot.containers.looseProjects) {
                SheetRow(project.title.ifBlank { stringResource(R.string.untitled) }, { add(Grant("project", project.id, "read")) })
            }
        }
    }
    if (look) {
        // Agents accept only listed icons and colours, so there is no "default" choice.
        AreaAppearanceSheet(icon, color, name, onPick = { i, c ->
            i?.let { icon = it }
            c?.let { color = it }
        }, onDismiss = { look = false })
    }
}
