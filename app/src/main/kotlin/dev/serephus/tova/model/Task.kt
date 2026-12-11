package dev.serephus.tova.model

/**
 * An entry in the task tree: either a leaf [Task] or a folder-like [Group].
 * A group's completion is derived from the tasks inside it.
 */
sealed interface Item {
    val id: String
    val title: String
    val done: Boolean

    data class Task(
        override val id: String,
        override val title: String,
        override val done: Boolean = false,
    ) : Item

    data class Group(
        override val id: String,
        override val title: String,
        val children: List<Item> = emptyList(),
    ) : Item {
        /**
         * A group is complete when it contains at least one task and every
         * nested task is complete. Empty groups are neutral and do not block
         * the completion of a parent group.
         */
        override val done: Boolean
            get() = children.taskProgress().let { it.total > 0 && it.done == it.total }
    }
}

data class VisibleItem(
    val item: Item,
    val depth: Int,
)

data class TaskProgress(
    val done: Int,
    val total: Int,
)

/** Completion of all leaf tasks in a tree; groups are structural only. */
fun List<Item>.taskProgress(): TaskProgress =
    fold(TaskProgress(done = 0, total = 0)) { acc, item ->
        val child = when (item) {
            is Item.Task -> TaskProgress(if (item.done) 1 else 0, 1)
            is Item.Group -> item.children.taskProgress()
        }
        TaskProgress(
            done = acc.done + child.done,
            total = acc.total + child.total,
        )
    }

/** Applies [transform] to the item with [id]. Returning `null` removes it. */
fun List<Item>.mapItem(id: String, transform: (Item) -> Item?): List<Item> =
    mapNotNull { item ->
        when {
            item.id == id -> transform(item)
            item is Item.Group && item.children.isNotEmpty() ->
                item.copy(children = item.children.mapItem(id, transform))

            else -> item
        }
    }

/**
 * Applies [transform] to every selected item. Selected groups are treated as a
 * single unit, so their contents are not traversed separately.
 */
fun List<Item>.updateSelected(
    ids: Set<String>,
    transform: (Item) -> Item?,
): List<Item> =
    mapNotNull { item ->
        when {
            item.id in ids -> transform(item)
            item is Item.Group && item.children.isNotEmpty() ->
                item.copy(children = item.children.updateSelected(ids, transform))

            else -> item
        }
    }

fun List<Item>.findItem(id: String): Item? {
    for (item in this) {
        if (item.id == id) return item
        if (item is Item.Group) {
            item.children.findItem(id)?.let { return it }
        }
    }
    return null
}

/**
 * IDs of the groups containing [id], nearest parent first, then its ancestors.
 * The item itself is not included.
 */
fun List<Item>.ancestorGroupIds(id: String): List<String> {
    fun find(items: List<Item>, targetId: String): List<String>? {
        for (item in items) {
            if (item.id == targetId) return emptyList()
            if (item is Item.Group) {
                find(item.children, targetId)?.let { return it + item.id }
            }
        }
        return null
    }
    return find(this, id).orEmpty()
}

/** Returns this item with every leaf task set to [done]. */
fun Item.withDone(done: Boolean): Item = when (this) {
    is Item.Task -> copy(done = done)
    is Item.Group -> copy(children = children.map { it.withDone(done) })
}

/** All nested item ids, excluding this item's own id. */
fun Item.descendantIds(): Set<String> = when (this) {
    is Item.Task -> emptySet()
    is Item.Group -> buildSet {
        for (child in children) {
            add(child.id)
            addAll(child.descendantIds())
        }
    }
}

/** Every group id in the tree, including the receiver's groups. */
fun List<Item>.groupIds(): Set<String> = buildSet {
    for (item in this@groupIds) {
        if (item is Item.Group) {
            add(item.id)
            addAll(item.children.groupIds())
        }
    }
}

/** Depth-first list of items whose parent chain is not collapsed. */
fun List<Item>.flattenVisible(
    collapsed: Set<String>,
    depth: Int = 0,
): List<VisibleItem> = buildList {
    fun visit(items: List<Item>, level: Int) {
        for (item in items) {
            add(VisibleItem(item, level))
            if (item is Item.Group && item.id !in collapsed) {
                visit(item.children, level + 1)
            }
        }
    }
    visit(this@flattenVisible, depth)
}

/**
 * Bottom-to-top order for a `reverseLayout` list. Root items keep their data
 * order from bottom to top, while each expanded group emits its children in
 * reverse before its header. The resulting visual order has group headers above
 * their children, and later root items above earlier ones.
 */
fun List<Item>.flattenBottomToTop(
    collapsed: Set<String>,
): List<VisibleItem> = buildList {
    fun append(item: Item, depth: Int) {
        if (item is Item.Group) {
            if (item.id !in collapsed) {
                for (child in item.children.asReversed()) {
                    append(child, depth + 1)
                }
            }
            add(VisibleItem(item, depth))
        } else {
            add(VisibleItem(item, depth))
        }
    }

    for (item in this@flattenBottomToTop) {
        append(item, 0)
    }
}

/** The visual top/bottom edge of a top-level block in the reversed list. */
data class BlockEdge(
    val isTop: Boolean,
    val isBottom: Boolean,
)

/**
 * Splits a bottom-to-top display list into top-level blocks and marks their
 * visual boundaries. A block ends at its depth-0 header/task; nested groups are
 * part of the surrounding top-level block, not blocks of their own.
 */
fun List<VisibleItem>.blockEdges(): Map<String, BlockEdge> {
    val edges = mutableMapOf<String, BlockEdge>()
    var start = 0
    while (start < size) {
        var end = start
        while (end < size && this[end].depth > 0) {
            end++
        }
        if (end >= size) {
            end = lastIndex
        }
        for (index in start..end) {
            edges[this[index].item.id] = BlockEdge(
                isTop = index == end,
                isBottom = index == start,
            )
        }
        start = end + 1
    }
    return edges
}

/** Where a dragged item should be placed. */
sealed interface DropTarget {
    data class Before(val id: String) : DropTarget
    data class After(val id: String) : DropTarget
    data class Into(val groupId: String) : DropTarget
}

data class ItemLocation(
    val parentId: String?,
    val index: Int,
)

fun List<Item>.locateItem(id: String, parentId: String? = null): ItemLocation? {
    for ((index, item) in withIndex()) {
        if (item.id == id) return ItemLocation(parentId, index)
        if (item is Item.Group) {
            item.children.locateItem(id, item.id)?.let { return it }
        }
    }
    return null
}

fun List<Item>.removeItem(id: String): List<Item> =
    mapNotNull { item ->
        when {
            item.id == id -> null
            item is Item.Group -> item.copy(children = item.children.removeItem(id))
            else -> item
        }
    }

fun List<Item>.insertItem(
    parentId: String?,
    index: Int,
    item: Item,
): List<Item> {
    if (parentId == null) {
        return toMutableList().apply {
            add(index.coerceIn(0, size), item)
        }
    }

    return map { current ->
        if (current is Item.Group) {
            if (current.id == parentId) {
                current.copy(
                    children = current.children.toMutableList().apply {
                        add(index.coerceIn(0, size), item)
                    },
                )
            } else {
                current.copy(
                    children = current.children.insertItem(parentId, index, item),
                )
            }
        } else {
            current
        }
    }
}

/**
 * Moves the item with [id] to the end of its siblings. In the reversed list
 * the end of the data order is the visual top, so a completed task ends up
 * above its still-open siblings.
 */
fun List<Item>.moveItemToEnd(id: String): List<Item> {
    val item = findItem(id) ?: return this
    val location = locateItem(id) ?: return this
    val siblings = if (location.parentId == null) {
        this
    } else {
        (findItem(location.parentId) as? Item.Group)?.children ?: return this
    }
    if (location.index == siblings.lastIndex) return this
    return removeItem(id).insertItem(location.parentId, siblings.lastIndex, item)
}

/**
 * Moves [draggedId] relative to [target], returning a new tree, or `null` when
 * the move is invalid or would not change anything. Groups cannot be moved
 * inside themselves or their own descendants.
 */
fun List<Item>.moveItem(
    draggedId: String,
    target: DropTarget,
): List<Item>? {
    val dragged = findItem(draggedId) ?: return null
    val draggedLocation = locateItem(draggedId) ?: return null
    val forbidden = dragged.descendantIds() + draggedId

    val destinationParentId: String?
    var destinationIndex: Int

    when (target) {
        is DropTarget.Before -> {
            if (target.id in forbidden) return null
            val location = locateItem(target.id) ?: return null
            destinationParentId = location.parentId
            destinationIndex = location.index
        }

        is DropTarget.After -> {
            if (target.id in forbidden) return null
            val location = locateItem(target.id) ?: return null
            destinationParentId = location.parentId
            destinationIndex = location.index + 1
        }

        is DropTarget.Into -> {
            if (target.groupId in forbidden) return null
            val group = findItem(target.groupId) as? Item.Group ?: return null
            destinationParentId = group.id
            destinationIndex = 0
        }
    }

    if (destinationParentId != null) {
        if (destinationParentId in forbidden) return null
        if (findItem(destinationParentId) !is Item.Group) return null
    }

    if (
        draggedLocation.parentId == destinationParentId &&
        draggedLocation.index < destinationIndex
    ) {
        destinationIndex--
    }

    val moved = removeItem(draggedId)
        .insertItem(destinationParentId, destinationIndex, dragged)

    return moved.takeIf { it != this }
}
