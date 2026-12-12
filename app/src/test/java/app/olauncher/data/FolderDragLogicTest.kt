package app.olauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderDragLogicTest {

    // Regression: dragging a single folder left crashed the launcher.
    // With one folder there is nothing to reorder, so drag must never start
    // and the move must be a no-op in both directions.
    @Test
    fun `single folder drag left is a no-op`() {
        assertFalse(shouldStartFolderDrag(childCount = 1, movedBeyondTouchSlop = true))

        val folders = mutableListOf("only")
        assertFalse(folders.moveItem(fromIndex = 0, targetIndex = -1))
        assertEquals(listOf("only"), folders)
    }

    @Test
    fun `single folder drag right is a no-op`() {
        assertFalse(shouldStartFolderDrag(childCount = 1, movedBeyondTouchSlop = true))

        val folders = mutableListOf("only")
        assertFalse(folders.moveItem(fromIndex = 0, targetIndex = 1))
        assertEquals(listOf("only"), folders)
    }

    @Test
    fun `drag starts only after moving beyond touch slop with siblings`() {
        assertFalse(shouldStartFolderDrag(childCount = 3, movedBeyondTouchSlop = false))
        assertTrue(shouldStartFolderDrag(childCount = 3, movedBeyondTouchSlop = true))
        assertFalse(shouldStartFolderDrag(childCount = 0, movedBeyondTouchSlop = true))
    }

    @Test
    fun `move first to last`() {
        val folders = mutableListOf("a", "b", "c")
        assertTrue(folders.moveItem(fromIndex = 0, targetIndex = 2))
        assertEquals(listOf("b", "c", "a"), folders)
    }

    @Test
    fun `move last to first`() {
        val folders = mutableListOf("a", "b", "c")
        assertTrue(folders.moveItem(fromIndex = 2, targetIndex = 0))
        assertEquals(listOf("c", "a", "b"), folders)
    }

    @Test
    fun `middle swaps both ways`() {
        val right = mutableListOf("a", "b", "c")
        assertTrue(right.moveItem(fromIndex = 1, targetIndex = 2))
        assertEquals(listOf("a", "c", "b"), right)

        val left = mutableListOf("a", "b", "c")
        assertTrue(left.moveItem(fromIndex = 1, targetIndex = 0))
        assertEquals(listOf("b", "a", "c"), left)
    }

    @Test
    fun `target index is clamped beyond bounds`() {
        val folders = mutableListOf("a", "b", "c")
        assertTrue(folders.moveItem(fromIndex = 0, targetIndex = 99))
        assertEquals(listOf("b", "c", "a"), folders)

        assertTrue(folders.moveItem(fromIndex = 2, targetIndex = -99))
        assertEquals(listOf("a", "b", "c"), folders)
    }

    @Test
    fun `same index and invalid from index are no-ops`() {
        val folders = mutableListOf("a", "b", "c")
        assertFalse(folders.moveItem(fromIndex = 1, targetIndex = 1))
        assertFalse(folders.moveItem(fromIndex = -1, targetIndex = 0))
        assertFalse(folders.moveItem(fromIndex = 3, targetIndex = 0))
        assertEquals(listOf("a", "b", "c"), folders)
    }

    @Test
    fun `target index counts passed sibling centers`() {
        // Row of 3, siblings centered at 50 and 150 (dragged folder excluded)
        val siblings = listOf(50f, 150f)
        assertEquals(0, folderDragTargetIndex(10f, siblings, childCount = 3))
        assertEquals(1, folderDragTargetIndex(100f, siblings, childCount = 3))
        assertEquals(2, folderDragTargetIndex(200f, siblings, childCount = 3))
    }

    @Test
    fun `target index clamps to row bounds`() {
        assertEquals(0, folderDragTargetIndex(-500f, listOf(50f, 150f), childCount = 3))
        assertEquals(2, folderDragTargetIndex(5000f, listOf(50f, 150f), childCount = 3))
        // Single folder: no siblings, index stays 0 wherever it is dragged
        assertEquals(0, folderDragTargetIndex(-500f, emptyList(), childCount = 1))
        assertEquals(0, folderDragTargetIndex(5000f, emptyList(), childCount = 1))
        assertEquals(-1, folderDragTargetIndex(0f, emptyList(), childCount = 0))
    }
}
