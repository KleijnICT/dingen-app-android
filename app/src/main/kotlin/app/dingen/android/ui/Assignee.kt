package app.dingen.android.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotInterested
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.dingen.android.DingenApplication
import app.dingen.android.R
import app.dingen.android.data.Agent
import app.dingen.android.data.AgentReach
import app.dingen.android.data.Snapshot
import app.dingen.android.ui.theme.DingenTheme
import app.dingen.core.Task

/** The agents that can be assignee of [task]: those whose grants reach it, and the current one. */
fun assignableAgents(agents: List<Agent>, task: Task, snapshot: Snapshot): List<Agent> {
    val reach = agents.filter { AgentReach.levelFor(it.grants, task, snapshot.account) != null }
    val current = agents.firstOrNull { it.memberId == task.assigneeId }
    return if (current != null && current !in reach) reach + current else reach
}

/** The name of an assignee: Me, an agent's name, or "Someone else". */
@Composable
fun assigneeName(assigneeId: String, userId: String?): String {
    val app = LocalContext.current.applicationContext as DingenApplication
    val members by app.agents.members.collectAsStateWithLifecycle()
    return when {
        userId != null && assigneeId == "user:$userId" -> stringResource(R.string.assignee_me)
        else -> members.firstOrNull { it.id == assigneeId }?.name ?: stringResource(if (assigneeId.startsWith("agent:")) R.string.assignee_agent else R.string.assignee_someone)
    }
}

/** Assign a task: nobody, me, or an agent that can reach it (api.md 4.2). */
@Composable
fun AssigneeSheet(task: Task, snapshot: Snapshot, userId: String?, editor: Editor, onDismiss: () -> Unit) {
    val dingenApp = LocalContext.current.applicationContext as DingenApplication
    val agents by dingenApp.agents.agents.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { dingenApp.agents.refresh() }
    val colors = DingenTheme.colors
    fun pick(id: String?) {
        onDismiss()
        editor.setAssignee(task.id, id)
    }
    Sheet(stringResource(R.string.field_assignee), onDismiss) {
        SheetRow(stringResource(R.string.assign_nobody), { pick(null) }, icon = Icons.Outlined.NotInterested, selected = task.assigneeId == null)
        if (userId != null) SheetRow(stringResource(R.string.assignee_me), { pick("user:$userId") }, icon = Icons.Outlined.PersonOutline, selected = task.assigneeId == "user:$userId")
        val choices = assignableAgents(agents, task, snapshot)
        if (choices.isEmpty()) {
            androidx.compose.material3.Text(stringResource(R.string.assign_no_agents), style = app.dingen.android.ui.theme.Type.sm, color = colors.muted, modifier = androidx.compose.ui.Modifier.padding(horizontal = app.dingen.android.ui.theme.Space.s5))
        }
        for (agent in choices) {
            SheetRow(agent.name, { pick(agent.memberId) }, selected = task.assigneeId == agent.memberId, leading = {
                areaIcon(agent.icon)?.let { androidx.compose.material3.Icon(it, contentDescription = null, tint = colors.area[agent.color] ?: colors.muted, modifier = androidx.compose.ui.Modifier.size(20.dp)) }
            })
        }
    }
}

/** The account's members and the signed-in user's member id, for rows that show an assignee. */
data class MemberInfo(val members: List<app.dingen.android.data.Member> = emptyList(), val me: String? = null)

val LocalMembers = androidx.compose.runtime.staticCompositionLocalOf { MemberInfo() }

/**
 * True when the app works without a server (standalone.md §3): then what
 * needs a server (members, assigning, activity, calendars, agents, the
 * account, administration) is not shown.
 */
val LocalStandalone = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * A small mark for whom a task is assigned to, on its row (the web app's
 * avatar): the agent's icon in its colour, or a person for someone else.
 * Nothing for a task assigned to yourself.
 */
@Composable
fun AssigneeMark(assigneeId: String) {
    val info = LocalMembers.current
    if (assigneeId == info.me) return
    val colors = DingenTheme.colors
    val member = info.members.firstOrNull { it.id == assigneeId }
    val icon = member?.icon?.let { areaIcon(it) } ?: Icons.Outlined.PersonOutline
    val name = member?.name ?: stringResource(if (assigneeId.startsWith("agent:")) R.string.assignee_agent else R.string.assignee_someone)
    androidx.compose.material3.Icon(
        icon,
        contentDescription = stringResource(R.string.assigned_to, name),
        tint = colors.area[member?.color] ?: colors.muted,
        modifier = androidx.compose.ui.Modifier.size(14.dp),
    )
}
