package app.dingen.android.ui

import app.dingen.core.Account
import app.dingen.core.MoveTarget
import app.dingen.core.Task
import app.dingen.core.Views

/**
 * Tasks grouped by where they live, in the order of the menu: the ones
 * without a project or area first, then the projects without an area, then
 * each area followed by its projects (the web app's `containerGroups`).
 * Each group keeps the order it is given.
 */
data class ContainerGroup(
    val key: String,
    val projectId: String?,
    val areaId: String?,
    val tasks: List<Task>,
    val target: MoveTarget,
)

object Grouping {
    fun keyOf(task: Task): String = when {
        task.projectId != null -> "project:" + task.projectId
        task.areaId != null -> "area:" + task.areaId
        else -> "none"
    }

    fun byContainer(tasks: List<Task>, containers: Views.Containers): List<ContainerGroup> {
        val byKey = LinkedHashMap<String, MutableList<Task>>()
        for (task in tasks) byKey.getOrPut(keyOf(task)) { mutableListOf() } += task
        val groups = mutableListOf<ContainerGroup>()
        val known = mutableSetOf("none")
        for (project in containers.looseProjects) known += "project:" + project.id
        for (area in containers.areas) {
            known += "area:" + area.id
            for (project in containers.projectsByArea[area.id] ?: emptyList()) known += "project:" + project.id
        }
        // A task whose container is not in the menu (a completed project
        // that still shows an open task, data this replica lacks) stays
        // visible with the ones without a container.
        val loose = byKey["none"].orEmpty() + byKey.filterKeys { it !in known }.values.flatten()
        if (loose.isNotEmpty()) groups += ContainerGroup("none", null, null, loose, MoveTarget.None)
        for (project in containers.looseProjects) {
            byKey["project:" + project.id]?.let { groups += ContainerGroup("project:" + project.id, project.id, null, it, MoveTarget.ToProject(project.id, null)) }
        }
        for (area in containers.areas) {
            byKey["area:" + area.id]?.let { groups += ContainerGroup("area:" + area.id, null, area.id, it, MoveTarget.ToArea(area.id)) }
            for (project in containers.projectsByArea[area.id] ?: emptyList()) {
                byKey["project:" + project.id]?.let { groups += ContainerGroup("project:" + project.id, project.id, area.id, it, MoveTarget.ToProject(project.id, null)) }
            }
        }
        return groups
    }

    /** The group key a [target] leads to, as [keyOf] gives it; null for a target that is no container. */
    fun keyOf(target: MoveTarget): String? = when (target) {
        is MoveTarget.ToProject -> "project:" + target.projectId
        is MoveTarget.ToArea -> "area:" + target.areaId
        MoveTarget.None -> "none"
        is MoveTarget.ToWhen -> null
    }

    /**
     * The tasks a drop on a group with [target] would take out of their own
     * project or area (hand round D1): such a drop asks first. A drop within
     * the task's own group, or a target that is no container, only reorders.
     */
    fun leaving(tasks: List<Task>, target: MoveTarget?): List<Task> {
        val key = target?.let(::keyOf) ?: return emptyList()
        return tasks.filter { keyOf(it) != key }
    }

    /** The area a task belongs to: its own, or its project's (the web app's `areaOfTask`). */
    fun areaOf(task: Task, account: Account): String? =
        if (task.projectId != null) account.projectsById[task.projectId]?.areaId else task.areaId
}
