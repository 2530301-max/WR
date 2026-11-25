package com.whatremain.world.map;

import com.whatremain.world.coord.GridCoord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Logical 2D grid with discrete height steps (elevation), collision rules, and line-of-sight raycasting.
 * Completely independent of tile pixel sizes or isometric camera math.
 */
public final class IsometricMap {

    public static final int MAX_CLIMBABLE_ELEVATION_DELTA = 1;

    private final int width;
    private final int height;
    private final LogicalTile[][] grid;

    public IsometricMap(int width, int height, TerrainDefinition defaultTerrain) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Map dimensions must be positive");
        }
        Objects.requireNonNull(defaultTerrain, "defaultTerrain");
        this.width = width;
        this.height = height;
        this.grid = new LogicalTile[width][height];
        for (int col = 0; col < width; col++) {
            for (int row = 0; row < height; row++) {
                grid[col][row] = new LogicalTile(col, row, 0, defaultTerrain);
            }
        }
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public boolean inBounds(int col, int row) {
        return col >= 0 && col < width && row >= 0 && row < height;
    }

    public boolean inBounds(GridCoord coord) {
        return inBounds(coord.col(), coord.row());
    }

    public LogicalTile tileAt(int col, int row) {
        if (!inBounds(col, row)) {
            throw new IndexOutOfBoundsException("Tile out of bounds: (" + col + ", " + row + ")");
        }
        return grid[col][row];
    }

    public LogicalTile tileAt(GridCoord coord) {
        return tileAt(coord.col(), coord.row());
    }

    public void setTile(int col, int row, int elevation, TerrainDefinition terrain) {
        if (!inBounds(col, row)) {
            throw new IndexOutOfBoundsException("Tile out of bounds: (" + col + ", " + row + ")");
        }
        Objects.requireNonNull(terrain, "terrain");
        grid[col][row] = new LogicalTile(col, row, elevation, terrain);
    }

    public boolean isWalkable(int col, int row) {
        return inBounds(col, row) && grid[col][row].walkable();
    }

    public boolean isWalkable(GridCoord coord) {
        return isWalkable(coord.col(), coord.row());
    }

    /**
     * Checks whether an actor can step directly between two adjacent tiles, enforcing:
     * 1) Both tiles in bounds and target walkable.
     * 2) Chebyshev distance == 1.
     * 3) Elevation delta <= {@link #MAX_CLIMBABLE_ELEVATION_DELTA}.
     * 4) No diagonal corner-cutting across blocked or sheer-cliff orthogonal neighbors.
     */
    public boolean canStep(GridCoord from, GridCoord to) {
        if (!inBounds(from) || !isWalkable(to)) {
            return false;
        }
        int dc = to.col() - from.col();
        int dr = to.row() - from.row();
        if (Math.abs(dc) > 1 || Math.abs(dr) > 1 || (dc == 0 && dr == 0)) {
            return false;
        }
        LogicalTile origin = tileAt(from);
        LogicalTile target = tileAt(to);
        if (Math.abs(target.elevation() - origin.elevation()) > MAX_CLIMBABLE_ELEVATION_DELTA) {
            return false;
        }
        if (dc != 0 && dr != 0) {
            GridCoord sideA = new GridCoord(from.col() + dc, from.row());
            GridCoord sideB = new GridCoord(from.col(), from.row() + dr);
            if (!isWalkable(sideA) || !isWalkable(sideB)) {
                return false;
            }
            if (Math.abs(tileAt(sideA).elevation() - origin.elevation()) > MAX_CLIMBABLE_ELEVATION_DELTA
                    || Math.abs(tileAt(sideB).elevation() - origin.elevation()) > MAX_CLIMBABLE_ELEVATION_DELTA) {
                return false;
            }
        }
        return true;
    }

    /**
     * Evaluates line-of-sight between two grid cells using a Bresenham supercover ray.
     * Intermediate tiles block sight if {@code blocksSight()} is true or if their elevation
     * strictly exceeds the interpolated sightline between source and destination eye levels.
     */
    public boolean hasLineOfSight(GridCoord from, GridCoord to) {
        if (!inBounds(from) || !inBounds(to)) {
            return false;
        }
        if (from.equals(to)) {
            return true;
        }
        double startEye = tileAt(from).elevation() + 1.0;
        double endEye = tileAt(to).elevation() + 1.0;

        int x0 = from.col();
        int y0 = from.row();
        int x1 = to.col();
        int y1 = to.row();

        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = Integer.compare(x1, x0);
        int sy = Integer.compare(y1, y0);
        int totalSteps = Math.max(dx, dy);

        int err = dx - dy;
        int cx = x0;
        int cy = y0;
        int step = 0;

        while (cx != x1 || cy != y1) {
            int e2 = 2 * err;
            int prevX = cx;
            int prevY = cy;
            if (e2 > -dy) {
                err -= dy;
                cx += sx;
            }
            if (e2 < dx) {
                err += dx;
                cy += sy;
            }
            step++;
            if (cx == x1 && cy == y1) {
                break;
            }
            // Supercover check on diagonal crossing: if both orthogonal corners block sight, ray is blocked
            if (cx != prevX && cy != prevY) {
                if (occludesRay(prevX + sx, prevY, startEye, endEye, (step - 0.5) / totalSteps)
                        && occludesRay(prevX, prevY + sy, startEye, endEye, (step - 0.5) / totalSteps)) {
                    return false;
                }
            }
            double t = (double) step / totalSteps;
            if (occludesRay(cx, cy, startEye, endEye, t)) {
                return false;
            }
        }
        return true;
    }

    private boolean occludesRay(int col, int row, double startEye, double endEye, double t) {
        if (!inBounds(col, row)) {
            return true;
        }
        LogicalTile tile = grid[col][row];
        if (tile.blocksSight()) {
            return true;
        }
        double rayHeight = startEye + t * (endEye - startEye);
        return tile.elevation() > rayHeight;
    }

    public List<LogicalTile> allTilesRowMajor() {
        List<LogicalTile> result = new ArrayList<>(width * height);
        for (int row = 0; row < height; row++) {
            for (int col = 0; col < width; col++) {
                result.add(grid[col][row]);
            }
        }
        return Collections.unmodifiableList(result);
    }
}
