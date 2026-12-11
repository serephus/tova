package dev.serephus.tova.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemTreeTest {

    private val sample = listOf(
        Item.Group(
            id = "home",
            title = "Home",
            children = listOf(
                Item.Task(id = "dishes", title = "Dishes", done = true),
                Item.Group(
                    id = "errands",
                    title = "Errands",
                    children = listOf(
                        Item.Task(id = "shop", title = "Shopping", done = true),
                        Item.Task(id = "post", title = "Post office"),
                    ),
                ),
                Item.Group(id = "empty", title = "Empty group"),
            ),
        ),
        Item.Task(id = "read", title = "Read"),
    )

    @Test
    fun groupCompletion_isDerivedFromNestedTasks() {
        assertFalse(sample.findItem("home")!!.done)
        assertFalse(sample.findItem("errands")!!.done)
        assertFalse(sample.findItem("empty")!!.done)

        val completed = sample.mapItem("post") { (it as Item.Task).copy(done = true) }

        assertTrue(completed.findItem("errands")!!.done)
        assertTrue(completed.findItem("home")!!.done)
        assertFalse(completed.findItem("empty")!!.done)
    }

    @Test
    fun taskProgress_countsLeafTasksOnly() {
        val progress = sample.taskProgress()
        assertEquals(2, progress.done)
        assertEquals(4, progress.total)
    }

    @Test
    fun flattenVisible_respectsCollapsedGroups() {
        val expanded = sample.flattenVisible(collapsed = emptySet())
        assertEquals(
            listOf("home", "dishes", "errands", "shop", "post", "empty", "read"),
            expanded.map { it.item.id },
        )
        assertEquals(listOf(0, 1, 1, 2, 2, 1, 0), expanded.map { it.depth })

        val collapsed = sample.flattenVisible(collapsed = setOf("home"))
        assertEquals(listOf("home", "read"), collapsed.map { it.item.id })

        val errandsCollapsed = sample.flattenVisible(collapsed = setOf("errands"))
        assertEquals(
            listOf("home", "dishes", "errands", "empty", "read"),
            errandsCollapsed.map { it.item.id },
        )
    }

    @Test
    fun flattenBottomToTop_keepsGroupHeadersAboveChildren() {
        val bottomToTop = sample.flattenBottomToTop(collapsed = emptySet())
        assertEquals(
            listOf("empty", "post", "shop", "errands", "dishes", "home", "read"),
            bottomToTop.map { it.item.id },
        )
        assertEquals(listOf(1, 2, 2, 1, 1, 0, 0), bottomToTop.map { it.depth })

        val visualTopToBottom = bottomToTop.asReversed()
        assertEquals(
            listOf("read", "home", "dishes", "errands", "shop", "post", "empty"),
            visualTopToBottom.map { it.item.id },
        )

        val collapsed = sample.flattenBottomToTop(collapsed = setOf("home"))
        assertEquals(listOf("home", "read"), collapsed.map { it.item.id })
    }

    @Test
    fun ancestorGroupIds_areNearestFirst() {
        assertEquals(listOf("errands", "home"), sample.ancestorGroupIds("shop"))
        assertEquals(listOf("home"), sample.ancestorGroupIds("errands"))
        assertEquals(listOf("home"), sample.ancestorGroupIds("dishes"))
        assertTrue(sample.ancestorGroupIds("read").isEmpty())
        assertTrue(sample.ancestorGroupIds("missing").isEmpty())
    }

    @Test
    fun blockEdges_keepNestedGroupsInsideTheTopLevelSurface() {
        val display = sample.flattenBottomToTop(collapsed = emptySet())
        val edges = display.blockEdges()

        val home = edges.getValue("home")
        assertTrue(home.isTop)
        assertFalse(home.isBottom)

        val empty = edges.getValue("empty")
        assertFalse(empty.isTop)
        assertTrue(empty.isBottom)

        val errands = edges.getValue("errands")
        assertFalse(errands.isTop)
        assertFalse(errands.isBottom)

        val read = edges.getValue("read")
        assertTrue(read.isTop)
        assertTrue(read.isBottom)
    }

    @Test
    fun withDone_cascadesToEveryNestedTask() {
        val completed = sample.updateSelected(setOf("home")) { it.withDone(true) }
        assertTrue(completed.findItem("home")!!.done)
        assertEquals(3, completed.taskProgress().done)

        val reopened = completed.updateSelected(setOf("home")) { it.withDone(false) }
        assertFalse(reopened.findItem("home")!!.done)
        assertEquals(0, reopened.taskProgress().done)
    }

    @Test
    fun deleteSelected_removesWholeSubtree() {
        val deleted = sample.updateSelected(setOf("errands")) { null }
        assertNull(deleted.findItem("errands"))
        assertNull(deleted.findItem("shop"))
        assertEquals(2, (deleted.findItem("home") as Item.Group).children.size)
    }

    @Test
    fun moveItem_reordersSiblings() {
        val items = listOf(
            Item.Task("a", "A"),
            Item.Task("b", "B"),
            Item.Task("c", "C"),
        )

        val reordered = items.moveItem("a", DropTarget.After("b"))!!
        assertEquals(listOf("b", "a", "c"), reordered.map { it.id })
    }

    @Test
    fun moveItem_movesTaskIntoGroup() {
        val items = listOf(
            Item.Group("group", "Group", children = listOf(Item.Task("a", "A"))),
            Item.Task("b", "B"),
        )

        val moved = items.moveItem("b", DropTarget.Into("group"))!!
        assertEquals(listOf("group"), moved.map { it.id })
        assertEquals(
            listOf("b", "a"),
            (moved.findItem("group") as Item.Group).children.map { it.id },
        )
    }

    @Test
    fun moveItem_movesTaskOutOfGroup() {
        val items = listOf(
            Item.Group("group", "Group", children = listOf(Item.Task("a", "A"))),
            Item.Task("b", "B"),
        )

        val moved = items.moveItem("a", DropTarget.After("group"))!!
        assertEquals(listOf("group", "a", "b"), moved.map { it.id })
        assertTrue((moved.findItem("group") as Item.Group).children.isEmpty())
    }

    @Test
    fun moveItem_reordersWithinGroup() {
        val items = listOf(
            Item.Group(
                id = "group",
                title = "Group",
                children = listOf(
                    Item.Task("a", "A"),
                    Item.Task("b", "B"),
                    Item.Task("c", "C"),
                ),
            ),
        )

        val moved = items.moveItem("a", DropTarget.After("c"))!!
        assertEquals(
            listOf("b", "c", "a"),
            (moved.findItem("group") as Item.Group).children.map { it.id },
        )
    }

    @Test
    fun moveItem_rejectsCycles() {
        val nested = listOf(
            Item.Group(
                id = "outer",
                title = "Outer",
                children = listOf(
                    Item.Group(
                        id = "inner",
                        title = "Inner",
                        children = listOf(Item.Task("a", "A")),
                    ),
                ),
            ),
        )

        assertNull(nested.moveItem("outer", DropTarget.Into("outer")))
        assertNull(nested.moveItem("outer", DropTarget.Into("inner")))
        assertNull(nested.moveItem("outer", DropTarget.Before("a")))
    }

    @Test
    fun moveItem_returnsNullForNoOp() {
        val items = listOf(
            Item.Task("a", "A"),
            Item.Task("b", "B"),
        )
        assertNull(items.moveItem("b", DropTarget.After("a")))
    }
}
