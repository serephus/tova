package dev.serephus.tova.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.serephus.tova.data.TaskStore
import dev.serephus.tova.model.DropTarget
import dev.serephus.tova.model.Item
import dev.serephus.tova.model.ancestorGroupIds
import dev.serephus.tova.model.descendantIds
import dev.serephus.tova.model.findItem
import dev.serephus.tova.model.groupIds
import dev.serephus.tova.model.mapItem
import dev.serephus.tova.model.moveItem
import dev.serephus.tova.model.moveItemToEnd
import dev.serephus.tova.model.updateSelected
import dev.serephus.tova.model.withDone
import java.util.UUID

/**
 * Holds the task/group tree, single-selection add target, and batch selection
 * mode. Every mutation is persisted.
 */
@Stable
class TodoState(
    private val store: TaskStore? = null,
    initialItems: List<Item> = store?.load().orEmpty(),
) {
    var items by mutableStateOf(initialItems)
        private set

    /** Groups start folded, so the first launch shows only top-level entries. */
    var collapsed by mutableStateOf(initialItems.groupIds())
        private set

    /** The row whose group/task will receive the next added task. */
    var selectedId by mutableStateOf<String?>(null)
        private set

    var sectionMode by mutableStateOf(false)
        private set

    var sectionSelection by mutableStateOf<Set<String>>(emptySet())
        private set

    val selectedItem: Item?
        get() = selectedId?.let { items.findItem(it) }

    fun isExpanded(id: String): Boolean = id !in collapsed

    fun expand(id: String) {
        collapsed = collapsed - id
    }

    fun toggleGroup(id: String) {
        val group = items.findItem(id) as? Item.Group ?: return
        if (group.children.isEmpty()) return
        if (id in collapsed) {
            collapsed = collapsed - id
            return
        }

        collapsed = collapsed + id
        val descendants = group.descendantIds()
        if (selectedId in descendants) {
            selectedId = null
        }
        if (sectionMode) {
            sectionSelection = sectionSelection - descendants
        }
    }

    fun select(id: String) {
        if (items.findItem(id) != null) {
            selectedId = id
        }
    }

    fun clearSelection() {
        selectedId = null
    }

    fun enterSectionMode(id: String) {
        if (items.findItem(id) == null) return
        selectedId = null
        sectionMode = true
        sectionSelection = setOf(id)
    }

    fun exitSectionMode() {
        sectionMode = false
        sectionSelection = emptySet()
    }

    fun toggleSectionSelection(id: String) {
        if (items.findItem(id) == null) return
        sectionSelection = if (id in sectionSelection) {
            sectionSelection - id
        } else {
            sectionSelection + id
        }
    }

    /**
     * Adds a task at the top level, inside a selected group, or by promoting a
     * selected task to a group. Returns the new task id for scrolling.
     */
    fun addTask(title: String): String? {
        val clean = title.trim()
        if (clean.isEmpty()) return null

        val newTask = Item.Task(id = UUID.randomUUID().toString(), title = clean)
        val targetId = selectedId?.takeIf { items.findItem(it) != null }
        if (targetId == null) {
            items = listOf(newTask) + items
            selectedId = null
        } else {
            val target = items.findItem(targetId)
            items = when (target) {
                is Item.Task -> items.mapItem(targetId) {
                    Item.Group(
                        id = target.id,
                        title = target.title,
                        children = listOf(newTask),
                    )
                }

                is Item.Group -> items.mapItem(targetId) {
                    target.copy(children = listOf(newTask) + target.children)
                }

                null -> listOf(newTask) + items
            }
            expand(targetId)
        }

        persist()
        return newTask.id
    }

    fun rename(id: String, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        items = items.mapItem(id) { item ->
            when (item) {
                is Item.Task -> item.copy(title = clean)
                is Item.Group -> item.copy(title = clean)
            }
        }
        persist()
    }

    /** Turns a task into an empty group while keeping its id, title and selection. */
    fun convertToGroup(id: String) {
        val task = items.findItem(id) as? Item.Task ?: return
        items = items.mapItem(id) {
            Item.Group(id = task.id, title = task.title)
        }
        persist()
    }

    /** Swipe completion and accessibility actions for a single task. */
    fun setTaskDone(id: String, done: Boolean) {
        val ancestorIds = if (done) items.ancestorGroupIds(id) else emptyList()
        var changed = false
        items = items.mapItem(id) { item ->
            if (item is Item.Task && item.done != done) {
                changed = true
                item.copy(done = done)
            } else {
                item
            }
        }
        if (changed) {
            if (done) {
                items = items.moveItemToEnd(id)
                moveCompletedGroupsToEnd(ancestorIds)
            }
            persist()
        }
    }

    /** Complete or reopen every selected item; groups cascade to their tasks. */
    fun batchSetDone(done: Boolean) {
        if (sectionSelection.isEmpty()) return
        val selected = sectionSelection
        val ancestorIds = if (done) {
            selected.flatMap { items.ancestorGroupIds(it) }.distinct()
        } else {
            emptyList()
        }
        items = items.updateSelected(selected) { it.withDone(done) }
        if (done) {
            for (id in selected) {
                if (items.findItem(id)?.done == true) {
                    items = items.moveItemToEnd(id)
                }
            }
            moveCompletedGroupsToEnd(ancestorIds)
        }
        exitSectionMode()
        persist()
    }

    /** Moves groups that just became complete to the end of their siblings. */
    private fun moveCompletedGroupsToEnd(groupIds: List<String>) {
        for (groupId in groupIds) {
            val group = items.findItem(groupId) as? Item.Group ?: continue
            if (group.done) {
                items = items.moveItemToEnd(groupId)
            }
        }
    }

    fun deleteItems(ids: Set<String>) {
        if (ids.isEmpty()) return
        items = items.updateSelected(ids) { null }
        if (selectedId != null && items.findItem(selectedId!!) == null) {
            selectedId = null
        }
        if (sectionMode) {
            exitSectionMode()
        }
        persist()
    }

    /** Reorders or reparents an item in selection mode. */
    fun moveItem(id: String, target: DropTarget) {
        val moved = items.moveItem(id, target) ?: return
        items = moved
        if (target is DropTarget.Into) {
            expand(target.groupId)
        }
        persist()
    }

    private fun persist() {
        store?.save(items)
    }
}
