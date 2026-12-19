package com.blacklauncher.app

import com.blacklauncher.app.model.ComponentKey
import com.blacklauncher.app.model.HomeItem
import com.blacklauncher.app.util.GridBounds
import com.blacklauncher.app.util.GridCollisionHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GridCollisionHelperTest {

    private val keyA = ComponentKey("com.example.a", "com.example.a.Main", 0L)
    private val keyB = ComponentKey("com.example.b", "com.example.b.Main", 0L)

    @Test
    fun overlaps_detectsMultiSpanIntersectionsAndAllowsTouchingEdges() {
        // 2x2 at (0,0) occupies cells [0..1, 0..1]
        assertTrue(GridCollisionHelper.overlaps(0, 0, 2, 2, 1, 1, 1, 1))
        assertTrue(GridCollisionHelper.overlaps(0, 0, 2, 2, 1, 0, 2, 1))

        // Touching right edge at x=2 or bottom edge at y=2 must NOT collide
        assertFalse(GridCollisionHelper.overlaps(0, 0, 2, 2, 2, 0, 1, 2))
        assertFalse(GridCollisionHelper.overlaps(0, 0, 2, 2, 0, 2, 2, 1))
        assertFalse(GridCollisionHelper.overlaps(0, 0, 2, 2, 2, 2, 2, 2))
    }

    @Test
    fun clampBounds_clampsBentoSpansAndShiftsInwardAtGridBoundaries() {
        // Expanding a rightmost 1x1 icon at (3, 4) on a 4x5 grid to 2x2 shifts inward to (2, 3)
        val shifted = GridCollisionHelper.clampBounds(
            cellX = 3,
            cellY = 4,
            spanX = 2,
            spanY = 2,
            cols = 4,
            rows = 5,
            maxSpanX = GridCollisionHelper.MAX_BENTO_SPAN_X,
            maxSpanY = GridCollisionHelper.MAX_BENTO_SPAN_Y
        )
        assertEquals(GridBounds(cellX = 2, cellY = 3, spanX = 2, spanY = 2), shifted)

        // Caps Bento spans to 4x2 even on a 5x7 grid
        val cappedBento = GridCollisionHelper.clampBounds(
            cellX = -2,
            cellY = -1,
            spanX = 5,
            spanY = 5,
            cols = 5,
            rows = 7,
            maxSpanX = GridCollisionHelper.MAX_BENTO_SPAN_X,
            maxSpanY = GridCollisionHelper.MAX_BENTO_SPAN_Y
        )
        assertEquals(GridBounds(cellX = 0, cellY = 0, spanX = 4, spanY = 2), cappedBento)

        // On a narrow 3x5 grid, max spanX is clamped to 3
        val narrowGrid = GridCollisionHelper.clampBounds(
            cellX = 1,
            cellY = 0,
            spanX = 4,
            spanY = 2,
            cols = 3,
            rows = 5,
            maxSpanX = GridCollisionHelper.MAX_BENTO_SPAN_X,
            maxSpanY = GridCollisionHelper.MAX_BENTO_SPAN_Y
        )
        assertEquals(GridBounds(cellX = 0, cellY = 0, spanX = 3, spanY = 2), narrowGrid)
    }

    @Test
    fun clampMovePosition_preservesMultiSpanFootprintInsideGrid() {
        // Moving a 2x2 Bento Folder to (3, 4) on a 4x5 grid clamps top-left to (2, 3)
        val moved = GridCollisionHelper.clampMovePosition(
            targetX = 3,
            targetY = 4,
            spanX = 2,
            spanY = 2,
            cols = 4,
            rows = 5
        )
        assertEquals(GridBounds(cellX = 2, cellY = 3, spanX = 2, spanY = 2), moved)

        // Negative drag coordinates clamp cleanly to (0, 0)
        val negMoved = GridCollisionHelper.clampMovePosition(
            targetX = -3,
            targetY = -2,
            spanX = 3,
            spanY = 1,
            cols = 4,
            rows = 5
        )
        assertEquals(GridBounds(cellX = 0, cellY = 0, spanX = 3, spanY = 1), negMoved)
    }

    @Test
    fun hasCollision_rejectsResizeOverExistingItemAndIgnoresSelfDockAndOtherPages() {
        val items = listOf(
            HomeItem.AppShortcut(1L, page = 1, cellX = 0, cellY = 0, isDock = false, key = keyA),
            HomeItem.Folder(
                id = 2L,
                page = 1,
                cellX = 1,
                cellY = 1,
                isDock = false,
                title = "Офис",
                members = listOf(keyA, keyB),
                spanX = 2,
                spanY = 2
            ),
            // Dock item at (0, 0) and Focus widget at (0, 0) and Page 2 item at (0, 1) must not collide with Page 1
            HomeItem.AppShortcut(3L, page = 0, cellX = 0, cellY = 0, isDock = true, key = keyB),
            HomeItem.Widget(4L, page = 0, cellX = 0, cellY = 0, spanX = 4, spanY = 1, appWidgetId = 9, provider = "p/w", isFocusSlot = true),
            HomeItem.AppShortcut(5L, page = 2, cellX = 0, cellY = 1, isDock = false, key = keyB)
        )

        // Resizing item 1 from (0,0,1,1) to (0,0,2,2) collides with folder 2 at (1,1,2,2)
        assertTrue(
            GridCollisionHelper.hasCollision(
                items = items,
                page = 1,
                cellX = 0,
                cellY = 0,
                spanX = 2,
                spanY = 2,
                excludeItemId = 1L
            )
        )

        // Resizing item 1 to (0,0,1,2) -> occupies (0,0) and (0,1), which is free on page 1!
        assertFalse(
            GridCollisionHelper.hasCollision(
                items = items,
                page = 1,
                cellX = 0,
                cellY = 0,
                spanX = 1,
                spanY = 2,
                excludeItemId = 1L
            )
        )

        // Resizing item 1 to (0,0,2,1) -> occupies (0,0) and (1,0), also free!
        assertFalse(
            GridCollisionHelper.hasCollision(
                items = items,
                page = 1,
                cellX = 0,
                cellY = 0,
                spanX = 2,
                spanY = 1,
                excludeItemId = 1L
            )
        )
    }

    @Test
    fun findFirstFreeBlock_accountsForMultiSpanObstaclesAndSpillsToNextPage() {
        // Fill top 4 rows on a 4x5 grid with a 4x4 widget, leaving only row 4 (1 row tall) free
        val items = listOf(
            HomeItem.Widget(10L, page = 1, cellX = 0, cellY = 0, spanX = 4, spanY = 4, appWidgetId = 1, provider = "a/b")
        )

        // A 2x1 pill fits on page 1 at (0, 4)
        assertEquals(
            Triple(1, 0, 4),
            GridCollisionHelper.findFirstFreeBlock(items, startPage = 1, cols = 4, rows = 5, spanX = 2, spanY = 1)
        )

        // A 2x2 Bento card cannot fit in 1 remaining row on page 1 -> spills cleanly to page 2 at (0, 0)
        assertEquals(
            Triple(2, 0, 0),
            GridCollisionHelper.findFirstFreeBlock(items, startPage = 1, cols = 4, rows = 5, spanX = 2, spanY = 2)
        )
    }

    @Test
    fun maxSpansForItem_distinguishesBentoItemsPinnedShortcutsAndWidgets() {
        val app = HomeItem.AppShortcut(1L, 1, 0, 0, false, keyA)
        val folder = HomeItem.Folder(2L, 1, 0, 0, false, "Папка", listOf(keyA))
        val pinned = HomeItem.PinnedShortcut(3L, 1, 0, 0, false, "pkg", "id", "Label")
        val widget = HomeItem.Widget(4L, 1, 0, 0, 2, 2, 11, "pkg/cls")

        assertEquals(4 to 2, GridCollisionHelper.maxSpansForItem(app, cols = 5, rows = 7))
        assertEquals(4 to 2, GridCollisionHelper.maxSpansForItem(folder, cols = 5, rows = 7))
        assertEquals(1 to 1, GridCollisionHelper.maxSpansForItem(pinned, cols = 5, rows = 7))
        assertEquals(5 to 7, GridCollisionHelper.maxSpansForItem(widget, cols = 5, rows = 7))
    }
}
