package com.blacklauncher.app.util

import com.blacklauncher.app.model.HomeItem

data class GridBounds(
    val cellX: Int,
    val cellY: Int,
    val spanX: Int,
    val spanY: Int
)

/**
 * Pure JVM-testable 2D grid bounding-box collision and edge-clamping engine for
 * multi-span Bento App Shortcuts, Live Folders, Widgets, and Neural Widgets.
 */
object GridCollisionHelper {

    const val MAX_BENTO_SPAN_X = 4
    const val MAX_BENTO_SPAN_Y = 2

    fun overlaps(
        ax: Int,
        ay: Int,
        asx: Int,
        asy: Int,
        bx: Int,
        by: Int,
        bsx: Int,
        bsy: Int
    ): Boolean {
        val safeAsx = asx.coerceAtLeast(1)
        val safeAsy = asy.coerceAtLeast(1)
        val safeBsx = bsx.coerceAtLeast(1)
        val safeBsy = bsy.coerceAtLeast(1)
        return ax < bx + safeBsx &&
            ax + safeAsx > bx &&
            ay < by + safeBsy &&
            ay + safeAsy > by
    }

    /**
     * Clamps a target resize/placement rectangle `(cellX, cellY, spanX, spanY)` so that:
     * - `spanX` fits inside `1..min(cols, maxSpanX)`
     * - `spanY` fits inside `1..min(rows, maxSpanY)`
     * - `cellX` fits inside `0..(cols - spanX)`
     * - `cellY` fits inside `0..(rows - spanY)`
     */
    fun clampBounds(
        cellX: Int,
        cellY: Int,
        spanX: Int,
        spanY: Int,
        cols: Int,
        rows: Int,
        maxSpanX: Int = cols,
        maxSpanY: Int = rows
    ): GridBounds {
        val safeCols = cols.coerceAtLeast(1)
        val safeRows = rows.coerceAtLeast(1)
        val capX = minOf(safeCols, maxSpanX.coerceAtLeast(1))
        val capY = minOf(safeRows, maxSpanY.coerceAtLeast(1))
        val sx = spanX.coerceIn(1, capX)
        val sy = spanY.coerceIn(1, capY)
        val cx = cellX.coerceIn(0, (safeCols - sx).coerceAtLeast(0))
        val cy = cellY.coerceIn(0, (safeRows - sy).coerceAtLeast(0))
        return GridBounds(cellX = cx, cellY = cy, spanX = sx, spanY = sy)
    }

    /**
     * Clamps a drag/move destination `(targetX, targetY)` while preserving the item's
     * multi-cell `[spanX, spanY]` footprint inside `(0..cols-spanX, 0..rows-spanY)`.
     */
    fun clampMovePosition(
        targetX: Int,
        targetY: Int,
        spanX: Int,
        spanY: Int,
        cols: Int,
        rows: Int
    ): GridBounds {
        val safeCols = cols.coerceAtLeast(1)
        val safeRows = rows.coerceAtLeast(1)
        val sx = spanX.coerceIn(1, safeCols)
        val sy = spanY.coerceIn(1, safeRows)
        val cx = targetX.coerceIn(0, (safeCols - sx).coerceAtLeast(0))
        val cy = targetY.coerceIn(0, (safeRows - sy).coerceAtLeast(0))
        return GridBounds(cellX = cx, cellY = cy, spanX = sx, spanY = sy)
    }

    fun maxSpansForItem(item: HomeItem, cols: Int, rows: Int): Pair<Int, Int> {
        val safeCols = cols.coerceAtLeast(1)
        val safeRows = rows.coerceAtLeast(1)
        return when (item) {
            is HomeItem.AppShortcut, is HomeItem.Folder ->
                minOf(safeCols, MAX_BENTO_SPAN_X) to minOf(safeRows, MAX_BENTO_SPAN_Y)
            is HomeItem.Widget, is HomeItem.NeuralWidget ->
                safeCols to safeRows
            is HomeItem.PinnedShortcut ->
                1 to 1
        }
    }

    fun findCollidingItems(
        items: List<HomeItem>,
        page: Int,
        cellX: Int,
        cellY: Int,
        spanX: Int,
        spanY: Int,
        excludeItemId: Long? = null,
        excludeItemIds: Set<Long> = emptySet()
    ): List<HomeItem> {
        if (items.isEmpty()) return emptyList()
        val result = ArrayList<HomeItem>(2)
        for (other in items) {
            if (other.isDock) continue
            if (other is HomeItem.Widget && other.isFocusSlot) continue
            if (other.page != page) continue
            if (excludeItemId != null && other.id == excludeItemId) continue
            if (excludeItemIds.isNotEmpty() && other.id in excludeItemIds) continue
            if (overlaps(
                    cellX,
                    cellY,
                    spanX,
                    spanY,
                    other.cellX,
                    other.cellY,
                    other.spanX,
                    other.spanY
                )
            ) {
                result.add(other)
            }
        }
        return result
    }

    fun hasCollision(
        items: List<HomeItem>,
        page: Int,
        cellX: Int,
        cellY: Int,
        spanX: Int,
        spanY: Int,
        excludeItemId: Long? = null,
        excludeItemIds: Set<Long> = emptySet()
    ): Boolean {
        for (other in items) {
            if (other.isDock) continue
            if (other is HomeItem.Widget && other.isFocusSlot) continue
            if (other.page != page) continue
            if (excludeItemId != null && other.id == excludeItemId) continue
            if (excludeItemIds.isNotEmpty() && other.id in excludeItemIds) continue
            if (overlaps(
                    cellX,
                    cellY,
                    spanX,
                    spanY,
                    other.cellX,
                    other.cellY,
                    other.spanX,
                    other.spanY
                )
            ) {
                return true
            }
        }
        return false
    }

    fun findFirstFreeBlock(
        items: List<HomeItem>,
        startPage: Int,
        cols: Int,
        rows: Int,
        spanX: Int = 1,
        spanY: Int = 1,
        excludeItemIds: Set<Long> = emptySet()
    ): Triple<Int, Int, Int> {
        val safeCols = cols.coerceAtLeast(1)
        val safeRows = rows.coerceAtLeast(1)
        val sx = spanX.coerceIn(1, safeCols)
        val sy = spanY.coerceIn(1, safeRows)
        var page = startPage.coerceAtLeast(1)
        while (page < 20) {
            for (y in 0..(safeRows - sy)) {
                for (x in 0..(safeCols - sx)) {
                    if (!hasCollision(
                            items = items,
                            page = page,
                            cellX = x,
                            cellY = y,
                            spanX = sx,
                            spanY = sy,
                            excludeItemIds = excludeItemIds
                        )
                    ) {
                        return Triple(page, x, y)
                    }
                }
            }
            page++
        }
        return Triple(startPage.coerceAtLeast(1), 0, 0)
    }
}
