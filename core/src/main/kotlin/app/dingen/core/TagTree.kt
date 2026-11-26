package app.dingen.core

/** Tags as a tree (conformance/tag-tree.json). */
object TagTree {
    data class Node(val tag: Tag, val depth: Int)

    /**
     * The live tags in tree order: each tag followed by its children,
     * siblings by order then id. A tag whose parent is deleted or missing is
     * at the top; tags in a loop of parents come after the rest, each at the
     * top with its children below it.
     */
    fun tree(tags: List<Tag>): List<Node> {
        val live = tags.filter { !it.deleted }
        val byId = live.associateBy { it.id }
        val children = live.groupBy { it.parentId?.takeIf { p -> p in byId } }
        val result = mutableListOf<Node>()
        val placed = HashSet<String>()
        fun walk(tag: Tag, depth: Int) {
            if (!placed.add(tag.id)) return
            result += Node(tag, depth)
            for (child in OrderKeys.sorted(children[tag.id].orEmpty(), { it.order }, { it.id })) walk(child, depth + 1)
        }
        for (top in OrderKeys.sorted(children[null].orEmpty(), { it.order }, { it.id })) walk(top, 0)
        // What is left sits in a loop of parents.
        for (tag in OrderKeys.sorted(live.filter { it.id !in placed }, { it.order }, { it.id })) walk(tag, 0)
        return result
    }

    /** A tag with an unknown space ([spaceOf] gives null) counts as being in every space. */
    private fun sameSpace(a: String?, b: String?): Boolean = a == null || b == null || a == b

    /** The tree without the tag itself, its descendants and tags in another space. */
    fun validParents(tags: List<Tag>, tagId: String, spaceOf: (String) -> String?): List<Node> {
        val nodes = tree(tags)
        val excluded = HashSet<String>().apply { add(tagId) }
        var grew = true
        val live = tags.filter { !it.deleted }
        while (grew) {
            grew = false
            for (t in live) if (t.parentId in excluded && excluded.add(t.id)) grew = true
        }
        val space = spaceOf(tagId)
        return nodes.filter { it.tag.id !in excluded && sameSpace(space, spaceOf(it.tag.id)) }
    }

    /** "empty", "taken", or null when the name may be used. */
    fun nameIssue(tags: List<Tag>, tagId: String?, typed: String, spaceOf: (String) -> String?): String? {
        val name = Tags.normalize(typed)
        if (name.isEmpty()) return "empty"
        val others = tags.filter { !it.deleted && it.id != tagId && Tags.same(it.title, name) }
        val taken = if (tagId == null) others.isNotEmpty() else others.any { sameSpace(spaceOf(tagId), spaceOf(it.id)) }
        return if (taken) "taken" else null
    }

    /** Per tag id, the open tasks (not deleted, not templates) that have it; tags without any are left out. */
    fun openTaskCounts(tasks: List<Task>): Map<String, Int> {
        val counts = LinkedHashMap<String, Int>()
        for (task in tasks) {
            if (task.deleted || task.isTemplate || task.status != Status.OPEN) continue
            for (id in task.tagIds.distinct()) counts[id] = (counts[id] ?: 0) + 1
        }
        return counts
    }
}
