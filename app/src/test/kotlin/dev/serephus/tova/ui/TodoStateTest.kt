package dev.serephus.tova.ui

import dev.serephus.tova.model.DropTarget
import dev.serephus.tova.model.Item
import dev.serephus.tova.model.findItem
import dev.serephus.tova.model.taskProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodoStateTest {

    @Test
    fun groupsStartFoldedIncludingNestedGroups() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group(
                    id = "group",
                    title = "Group",
                    children = listOf(
                        Item.Task("task", "Task"),
                        Item.Group(
                            id = "nested",
                            title = "Nested",
                            children = listOf(Item.Task("child", "Child")),
                        ),
                    ),
                ),
                Item.Task("top", "Top"),
            ),
        )

        assertEquals(setOf("group", "nested"), state.collapsed)
        assertFalse(state.isExpanded("group"))
        assertFalse(state.isExpanded("nested"))
        assertTrue(state.isExpanded("top"))
    }

    @Test
    fun addToSelectedTask_promotesItToAGroup() {
        val state = TodoState(
            initialItems = listOf(Item.Task("task", "Groceries")),
        )

        state.select("task")
        val childId = state.addTask("Milk")

        val group = state.items.single() as Item.Group
        assertEquals("task", group.id)
        assertEquals("Groceries", group.title)
        assertEquals(listOf(childId), group.children.map { it.id })
        assertEquals("task", state.selectedId)
        assertTrue(state.isExpanded("task"))
    }

    @Test
    fun addToSelectedGroup_prependsNewestChildAndExpands() {
        val state = TodoState(
            initialItems = listOf(Item.Group("group", "Groceries")),
        )

        state.select("group")
        val firstId = state.addTask("Milk")
        val secondId = state.addTask("Bread")

        val group = state.items.single() as Item.Group
        assertEquals(listOf(secondId, firstId), group.children.map { it.id })
        assertTrue(state.isExpanded("group"))
        assertEquals("group", state.selectedId)
    }

    @Test
    fun addWithoutSelection_createsTopLevelTask() {
        val state = TodoState(
            initialItems = listOf(Item.Task("existing", "Existing")),
        )

        val id = state.addTask("New")

        assertEquals(listOf(id, "existing"), state.items.map { it.id })
        assertNull(state.selectedId)
    }

    @Test
    fun convertToGroup_turnsTaskIntoEmptyGroupAndKeepsSelection() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group(
                    id = "parent",
                    title = "Parent",
                    children = listOf(Item.Task("task", "Groceries")),
                ),
            ),
        )

        state.select("task")
        state.convertToGroup("task")

        val group = state.items.findItem("task") as Item.Group
        assertEquals("Groceries", group.title)
        assertTrue(group.children.isEmpty())
        assertEquals("task", state.selectedId)
    }

    @Test
    fun convertToGroup_leavesExistingGroupsUntouched() {
        val original = Item.Group(
            id = "group",
            title = "Group",
            children = listOf(Item.Task("task", "Task")),
        )
        val state = TodoState(initialItems = listOf(original))

        state.convertToGroup("group")

        assertEquals(listOf(original), state.items)
    }

    @Test
    fun setTaskDone_movesCompletedTaskToTheEnd() {
        val state = TodoState(
            initialItems = listOf(
                Item.Task("a", "A"),
                Item.Task("b", "B"),
                Item.Task("c", "C"),
            ),
        )

        state.setTaskDone("a", true)

        assertEquals(listOf("b", "c", "a"), state.items.map { it.id })
    }

    @Test
    fun setTaskDone_movesCompletedTaskToTheEndOfItsGroup() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group(
                    id = "group",
                    title = "Group",
                    children = listOf(
                        Item.Task("a", "A"),
                        Item.Task("b", "B"),
                    ),
                ),
            ),
        )

        state.setTaskDone("a", true)

        val group = state.items.single() as Item.Group
        assertEquals(listOf("b", "a"), group.children.map { it.id })
    }

    @Test
    fun setTaskDone_movesCompletedGroupToEndOfRoot() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group(
                    id = "group",
                    title = "Group",
                    children = listOf(Item.Task("task", "Task")),
                ),
                Item.Task("other", "Other"),
            ),
        )

        state.setTaskDone("task", true)

        assertEquals(listOf("other", "group"), state.items.map { it.id })
        assertTrue((state.items.findItem("group") as Item.Group).done)
    }

    @Test
    fun setTaskDone_movesNestedCompletedGroupWithoutMovingIncompleteParent() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group(
                    id = "outer",
                    title = "Outer",
                    children = listOf(
                        Item.Group(
                            id = "inner",
                            title = "Inner",
                            children = listOf(Item.Task("task", "Task")),
                        ),
                        Item.Task("open", "Open"),
                    ),
                ),
                Item.Task("other", "Other"),
            ),
        )

        state.setTaskDone("task", true)

        assertEquals(listOf("outer", "other"), state.items.map { it.id })
        val outer = state.items.findItem("outer") as Item.Group
        assertFalse(outer.done)
        assertEquals(listOf("open", "inner"), outer.children.map { it.id })
        assertTrue((outer.children.find { it.id == "inner" } as Item.Group).done)
    }

    @Test
    fun setTaskDone_movesCompletedAncestorGroupsOutermostLast() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group(
                    id = "outer",
                    title = "Outer",
                    children = listOf(
                        Item.Group(
                            id = "inner",
                            title = "Inner",
                            children = listOf(Item.Task("task", "Task")),
                        ),
                    ),
                ),
                Item.Task("other", "Other"),
            ),
        )

        state.setTaskDone("task", true)

        assertEquals(listOf("other", "outer"), state.items.map { it.id })
        val outer = state.items.findItem("outer") as Item.Group
        assertTrue(outer.done)
        assertTrue((outer.children.single() as Item.Group).done)
    }

    @Test
    fun setTaskDone_doesNotMoveIncompleteGroup() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group(
                    id = "group",
                    title = "Group",
                    children = listOf(
                        Item.Task("a", "A"),
                        Item.Task("b", "B"),
                    ),
                ),
                Item.Task("other", "Other"),
            ),
        )

        state.setTaskDone("a", true)

        assertEquals(listOf("group", "other"), state.items.map { it.id })
        assertFalse((state.items.findItem("group") as Item.Group).done)
    }

    @Test
    fun batchSetDone_movesAncestorGroupCompletedByTaskSelection() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group(
                    id = "group",
                    title = "Group",
                    children = listOf(
                        Item.Task("open", "Open"),
                        Item.Task("done", "Done", done = true),
                    ),
                ),
                Item.Task("other", "Other"),
            ),
        )

        state.enterSectionMode("open")
        state.batchSetDone(true)

        assertEquals(listOf("other", "group"), state.items.map { it.id })
        assertTrue((state.items.findItem("group") as Item.Group).done)
    }

    @Test
    fun batchSetDone_doesNotMoveAnEmptyGroup() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group("empty", "Empty"),
                Item.Task("other", "Other"),
            ),
        )

        state.enterSectionMode("empty")
        state.batchSetDone(true)

        assertEquals(listOf("empty", "other"), state.items.map { it.id })
    }

    @Test
    fun batchSetDone_movesCompletedItemsToTheEnd() {
        val state = TodoState(
            initialItems = listOf(
                Item.Task("a", "A"),
                Item.Task("b", "B"),
                Item.Task("c", "C"),
            ),
        )

        state.enterSectionMode("a")
        state.toggleSectionSelection("b")
        state.batchSetDone(true)

        assertEquals(listOf("c", "a", "b"), state.items.map { it.id })
    }

    @Test
    fun batchSetDone_cascadesThroughGroupsAndExitsSectionMode() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group(
                    id = "group",
                    title = "Group",
                    children = listOf(
                        Item.Task("a", "A"),
                        Item.Group(
                            id = "nested",
                            title = "Nested",
                            children = listOf(Item.Task("b", "B")),
                        ),
                    ),
                ),
            ),
        )

        state.enterSectionMode("group")
        state.batchSetDone(true)

        val progress = state.items.taskProgress()
        assertEquals(2, progress.done)
        assertEquals(2, progress.total)
        assertFalse(state.sectionMode)
        assertTrue(state.sectionSelection.isEmpty())
    }

    @Test
    fun deleteItem_keepsAnEmptiedGroupAndClearsSelection() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group(
                    id = "group",
                    title = "Group",
                    children = listOf(Item.Task("task", "Task")),
                ),
            ),
        )

        state.select("task")
        state.deleteItems(setOf("task"))

        assertNull(state.items.findItem("task"))
        assertNull(state.selectedId)
        assertTrue((state.items.findItem("group") as Item.Group).children.isEmpty())
    }

    @Test
    fun moveItem_reparentsAndKeepsSectionMode() {
        val state = TodoState(
            initialItems = listOf(
                Item.Group("group", "Group"),
                Item.Task("task", "Task"),
            ),
        )

        state.enterSectionMode("task")
        state.moveItem("task", DropTarget.Into("group"))

        assertEquals(listOf("group"), state.items.map { it.id })
        val group = state.items.single() as Item.Group
        assertEquals(listOf("task"), group.children.map { it.id })
        assertTrue(state.sectionMode)
        assertEquals(setOf("task"), state.sectionSelection)    }
}
