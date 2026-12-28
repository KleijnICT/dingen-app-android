package app.dingen.core

/**
 * Which list a task or project is in, and in what order (entities.md
 * section 10; pinned by conformance/views.json).
 */
object Views {
    data class Dated<T>(val item: T, val date: String)

    data class TaskLists(
        val inbox: List<Task>,
        val today: List<Task>,
        val upcoming: List<Dated<Task>>,
        val anytime: List<Task>,
        val someday: List<Task>,
        val logbook: List<Task>,
    )

    data class ProjectLists(
        val today: List<Project>,
        val upcoming: List<Dated<Project>>,
        val someday: List<Project>,
        val logbook: List<Project>,
    )

    data class Lists(val tasks: TaskLists, val projects: ProjectLists)

    private fun <T> byOrder(items: Iterable<T>, order: (T) -> String, id: (T) -> String): List<T> =
        OrderKeys.sorted(items, order, id)

    /** Newest `completedAt` first; items without a readable time go last. */
    private fun <T> newestFirst(items: List<T>, completedAt: (T) -> String?, id: (T) -> String): List<T> =
        items.sortedWith { x, y ->
            val a = parseInstant(completedAt(x))
            val b = parseInstant(completedAt(y))
            when {
                a != null && b != null && a != b -> b.compareTo(a)
                a == null && b != null -> 1
                a != null && b == null -> -1
                else -> id(x).compareTo(id(y))
            }
        }

    fun lists(account: Account, today: String): Lists {
        val projects = account.projectsById

        // A task whose project is completed, canceled or deleted is in no
        // list except the Logbook. A project this replica does not hold says
        // nothing about the task, so the task stays visible.
        fun projectIsLive(task: Task): Boolean {
            val project = task.projectId?.let { projects[it] } ?: return true
            return !project.deleted && project.status == Status.OPEN
        }

        val live = account.tasks.filter { !it.deleted && !it.isTemplate }
        val open = live.filter { it.status == Status.OPEN && projectIsLive(it) }

        fun inToday(date: String?, deadline: String?): Boolean =
            (date != null && date <= today) || (deadline != null && deadline <= today)

        fun upcomingDate(date: String?, deadline: String?): String? = when {
            inToday(date, deadline) -> null
            date != null && date > today -> date
            deadline != null && deadline > today -> deadline
            else -> null
        }

        val inbox = byOrder(open.filter { it.projectId == null && it.areaId == null }, { it.order }, { it.id })
        val todayTasks = byOrder(open.filter { inToday(it.whenDate, it.deadline) }, { it.todayKey }, { it.id })
        val upcoming = open.mapNotNull { task -> upcomingDate(task.whenDate, task.deadline)?.let { Dated(task, it) } }
            .sortedWith(compareBy<Dated<Task>> { it.date }.thenBy { it.item.order }.thenBy { it.item.id })
        // A project that waits (on Someday, or planned for a later date) holds
        // its anytime tasks back from Anytime; its date is not copied to them
        // (entities.md §4.2). Its tasks with a date or deadline stay in Today
        // and Upcoming as usual.
        fun waits(project: Project?): Boolean = when (val w = project?.whenValue) {
            null -> false
            When.Someday -> true
            is When.OnDate -> w.date > today
            else -> false
        }
        val anytime = byOrder(
            open.filter { task ->
                task.whenValue == When.Anytime && !inToday(task.whenDate, task.deadline) &&
                    !waits(task.projectId?.let { projects[it] })
            },
            { it.order },
            { it.id },
        )
        val someday = byOrder(open.filter { it.whenValue == When.Someday }, { it.order }, { it.id })
        val logbook = newestFirst(live.filter { it.status != Status.OPEN }, { it.completedAt }, { it.id })

        val liveProjects = account.projects.filter { !it.deleted }
        val openProjects = liveProjects.filter { it.status == Status.OPEN }
        val projectLists = ProjectLists(
            today = byOrder(openProjects.filter { inToday(it.whenDate, it.deadline) }, { it.order }, { it.id }),
            // Projects keep their own order here; conformance/views.json pins this.
            upcoming = byOrder(openProjects, { it.order }, { it.id })
                .mapNotNull { project -> upcomingDate(project.whenDate, project.deadline)?.let { Dated(project, it) } },
            someday = byOrder(openProjects.filter { it.whenValue == When.Someday }, { it.order }, { it.id }),
            logbook = newestFirst(liveProjects.filter { it.status != Status.OPEN }, { it.completedAt }, { it.id }),
        )
        return Lists(TaskLists(inbox, todayTasks, upcoming, anytime, someday, logbook), projectLists)
    }

    data class ChecklistProgress(val items: List<ChecklistItem>, val done: Int, val total: Int)

    data class Containers(
        /** Live areas in order. */
        val areas: List<Area>,
        /** Open projects without an area. */
        val looseProjects: List<Project>,
        /** Open projects per area, for every area. */
        val projectsByArea: Map<String, List<Project>>,
        /** Tasks directly in an area (completed ones too, templates not). */
        val tasksByArea: Map<String, List<Task>>,
        val tasksByProject: Map<String, List<Task>>,
        val headingsByProject: Map<String, List<Heading>>,
        /** completed / (open + completed); 0 without tasks. */
        val progressByProject: Map<String, Double>,
        val checklistByTask: Map<String, ChecklistProgress>,
    )

    fun containers(account: Account): Containers {
        val openProjects = account.projects.filter { !it.deleted && it.status == Status.OPEN }
        val liveTasks = account.tasks.filter { !it.deleted && !it.isTemplate }
        val projectsByArea = LinkedHashMap<String, List<Project>>()
        val tasksByArea = LinkedHashMap<String, List<Task>>()
        for (area in account.areas) {
            projectsByArea[area.id] = byOrder(openProjects.filter { it.areaId == area.id }, { it.order }, { it.id })
            tasksByArea[area.id] = byOrder(liveTasks.filter { it.areaId == area.id && it.projectId == null }, { it.order }, { it.id })
        }
        val tasksByProject = LinkedHashMap<String, List<Task>>()
        val headingsByProject = LinkedHashMap<String, List<Heading>>()
        val progress = LinkedHashMap<String, Double>()
        val liveHeadings = account.headings.filter { !it.deleted }
        for (project in account.projects) {
            val tasks = byOrder(liveTasks.filter { it.projectId == project.id }, { it.order }, { it.id })
            tasksByProject[project.id] = tasks
            headingsByProject[project.id] = byOrder(liveHeadings.filter { it.projectId == project.id }, { it.order }, { it.id })
            val completed = tasks.count { it.status == Status.COMPLETED }
            val openCount = tasks.count { it.status == Status.OPEN }
            progress[project.id] = if (completed + openCount == 0) 0.0 else completed.toDouble() / (completed + openCount)
        }
        val itemsByTask = account.checklist.filter { !it.deleted }.groupBy { it.taskId }
        val checklistByTask = LinkedHashMap<String, ChecklistProgress>()
        for (task in account.tasks) {
            val items = byOrder(itemsByTask[task.id] ?: emptyList(), { it.order }, { it.id })
            checklistByTask[task.id] = ChecklistProgress(items, items.count { it.done }, items.size)
        }
        return Containers(
            areas = byOrder(account.areas.filter { !it.deleted }, { it.order }, { it.id }),
            looseProjects = byOrder(openProjects.filter { it.areaId == null }, { it.order }, { it.id }),
            projectsByArea = projectsByArea,
            tasksByArea = tasksByArea,
            tasksByProject = tasksByProject,
            headingsByProject = headingsByProject,
            progressByProject = progress,
            checklistByTask = checklistByTask,
        )
    }
}
