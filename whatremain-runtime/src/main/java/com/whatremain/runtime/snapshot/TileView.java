package com.whatremain.runtime.snapshot;

/**
 * Immutable read-model of a single logical map cell.
 */
public record TileView(
        int col,
        int row,
        int elevation,
        String terrainId,
        boolean walkable,
        boolean blocksSight
) {
}
