package com.android.launcher3.util;

import android.graphics.Rect;

import androidx.annotation.Nullable;

import com.android.launcher3.model.data.ItemInfo;

/**
 * Utility object to manage the occupancy in a grid.
 */
public class GridOccupancy {

    private final int mCountX;
    private final int mCountY;

    public final boolean[][] cells;

    public GridOccupancy(int countX, int countY) {
        mCountX = countX;
        mCountY = countY;
        cells = new boolean[countX][countY];
    }

    /**
     * Find the first vacant cell, if there is one.
     *
     * @param vacantOut Holds the x and y coordinate of the vacant cell
     * @param spanX Horizontal cell span.
     * @param spanY Vertical cell span.
     *
     * @return true if a vacant cell was found
     */
    public boolean findVacantCell(int[] vacantOut, int spanX, int spanY) {
        for (int y = 0; (y + spanY) <= mCountY; y++) {
            for (int x = 0; (x + spanX) <= mCountX; x++) {
                if (isRegionVacant(x, y, spanX, spanY)) {
                    vacantOut[0] = x;
                    vacantOut[1] = y;
                    return true;
                }
            }
        }
        return false;
    }

    /** Cosmic: cells a theme covers, by column and row. They count as used whatever is marked or cleared. */
    @Nullable
    private boolean[][] mFixed;

    public void setFixed(@Nullable boolean[][] fixed) {
        mFixed = fixed;
        applyFixed();
    }

    /** Whether a theme covers any of these cells. */
    public boolean touchesFixed(int cellX, int cellY, int spanX, int spanY) {
        if (mFixed == null) return false;
        for (int x = Math.max(0, cellX); x < cellX + spanX && x < mFixed.length; x++) {
            for (int y = Math.max(0, cellY); y < cellY + spanY && y < mFixed[x].length; y++) {
                if (mFixed[x][y]) return true;
            }
        }
        return false;
    }

    private void applyFixed() {
        if (mFixed == null) return;
        for (int x = 0; x < mCountX && x < mFixed.length; x++) {
            for (int y = 0; y < mCountY && y < mFixed[x].length; y++) cells[x][y] |= mFixed[x][y];
        }
    }

    public void copyTo(GridOccupancy dest) {
        for (int i = 0; i < mCountX; i++) {
            for (int j = 0; j < mCountY; j++) {
                dest.cells[i][j] = cells[i][j];
            }
        }
    }

    public boolean isRegionVacant(int x, int y, int spanX, int spanY) {
        int x2 = x + spanX - 1;
        int y2 = y + spanY - 1;
        if (x < 0 || y < 0 || x2 >= mCountX || y2 >= mCountY) {
            return false;
        }
        for (int i = x; i <= x2; i++) {
            for (int j = y; j <= y2; j++) {
                if (cells[i][j]) {
                    return false;
                }
            }
        }
        return true;
    }

    public void markCells(int cellX, int cellY, int spanX, int spanY, boolean value) {
        if (cellX < 0 || cellY < 0) return;
        for (int x = cellX; x < cellX + spanX && x < mCountX; x++) {
            for (int y = cellY; y < cellY + spanY && y < mCountY; y++) {
                cells[x][y] = value;
            }
        }
        if (!value) applyFixed();
    }

    public void markCells(Rect r, boolean value) {
        markCells(r.left, r.top, r.width(), r.height(), value);
    }

    public void markCells(CellAndSpan cell, boolean value) {
        markCells(cell.cellX, cell.cellY, cell.spanX, cell.spanY, value);
    }

    public void markCells(ItemInfo item, boolean value) {
        markCells(item.cellX, item.cellY, item.spanX, item.spanY, value);
    }

    public void clear() {
        markCells(0, 0, mCountX, mCountY, false);
    }

    @Override
    public String toString() {
        StringBuilder s = new StringBuilder("Grid: \n");
        for (int y = 0; y < mCountY; y++) {
            for (int x = 0; x < mCountX; x++) {
                s.append(cells[x][y] ? 1 : 0).append(" ");
            }
            s.append("\n");
        }
        return s.toString();
    }
}
