package com.whatremain.javafx.iso;

/**
 * Inclusive bounding rectangle of visible grid tiles after viewport frustum culling.
 */
public record TileBounds(int minCol, int maxCol, int minRow, int maxRow) {

    public boolean isEmpty() {
        return maxCol < minCol || maxRow < minRow;
    }

    public boolean contains(int col, int row) {
        return !isEmpty()
                && col >= minCol && col <= maxCol
                && row >= minRow && row <= maxRow;
    }

    public int tileCount() {
        if (isEmpty()) {
            return 0;
        }
        return (maxCol - minCol + 1) * (maxRow - minRow + 1);
    }
}
