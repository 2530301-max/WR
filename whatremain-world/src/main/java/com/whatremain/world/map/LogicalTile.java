package com.whatremain.world.map;

import java.util.Objects;

/**
 * Immutable cell inside an {@link IsometricMap}.
 */
public record LogicalTile(
        int col,
        int row,
        int elevation,
        TerrainDefinition terrain
) {
    public LogicalTile {
        Objects.requireNonNull(terrain, "terrain");
    }

    public boolean walkable() {
        return terrain.walkable();
    }

    public boolean blocksSight() {
        return terrain.blocksSight();
    }
}
