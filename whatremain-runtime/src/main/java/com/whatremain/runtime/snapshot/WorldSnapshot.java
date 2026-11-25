package com.whatremain.runtime.snapshot;

import java.util.List;
import java.util.Objects;

/**
 * Complete, deeply immutable point-in-time read-model of the simulation world.
 * Safe to render on any presentation thread without locking or mutating domain state.
 */
public record WorldSnapshot(
        long tickNumber,
        int mapWidth,
        int mapHeight,
        List<TileView> tiles,
        List<EntityView> entities,
        PlayerHudView playerHud
) {
    public WorldSnapshot {
        tiles = List.copyOf(Objects.requireNonNull(tiles, "tiles"));
        entities = List.copyOf(Objects.requireNonNull(entities, "entities"));
        Objects.requireNonNull(playerHud, "playerHud");
    }
}
