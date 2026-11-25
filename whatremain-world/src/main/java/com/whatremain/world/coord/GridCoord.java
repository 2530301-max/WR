package com.whatremain.world.coord;

import java.util.List;

/**
 * Discrete 2D tile coordinate on the logical isometric grid.
 */
public record GridCoord(int col, int row) {

    public int manhattanDistance(GridCoord other) {
        return Math.abs(this.col - other.col) + Math.abs(this.row - other.row);
    }

    public int chebyshevDistance(GridCoord other) {
        return Math.max(Math.abs(this.col - other.col), Math.abs(this.row - other.row));
    }

    public double euclideanDistance(GridCoord other) {
        double dc = this.col - other.col;
        double dr = this.row - other.row;
        return Math.hypot(dc, dr);
    }

    public WorldPos toCenterWorldPos(double elevation) {
        return new WorldPos(col + 0.5, row + 0.5, elevation);
    }

    public List<GridCoord> neighbors8() {
        return List.of(
                new GridCoord(col, row - 1),
                new GridCoord(col + 1, row - 1),
                new GridCoord(col + 1, row),
                new GridCoord(col + 1, row + 1),
                new GridCoord(col, row + 1),
                new GridCoord(col - 1, row + 1),
                new GridCoord(col - 1, row),
                new GridCoord(col - 1, row - 1)
        );
    }
}
