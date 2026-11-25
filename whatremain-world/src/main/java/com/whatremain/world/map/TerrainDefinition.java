package com.whatremain.world.map;

import com.whatremain.kernel.asset.AssetId;
import com.whatremain.kernel.asset.Definition;

import java.util.Objects;

/**
 * Logical definition of a terrain surface (walkability, sight occlusion, ambient corruption/radiation).
 */
public record TerrainDefinition(
        String id,
        AssetId visualAsset,
        boolean walkable,
        boolean blocksSight,
        int corruptionHazardPerSecond
) implements Definition<String> {

    public TerrainDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(visualAsset, "visualAsset");
        if (id.isBlank()) {
            throw new IllegalArgumentException("Terrain id must not be blank");
        }
        if (corruptionHazardPerSecond < 0) {
            throw new IllegalArgumentException("corruptionHazardPerSecond must be >= 0");
        }
    }
}
