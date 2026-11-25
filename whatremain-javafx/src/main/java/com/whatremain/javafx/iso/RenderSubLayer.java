package com.whatremain.javafx.iso;

/**
 * Semantic tie-breaker ordering within the same topological depth band in Painter's Algorithm.
 */
public enum RenderSubLayer {
    TERRAIN_BLOCK,
    GROUND_PROP,
    SHADOW,
    CORPSE,
    LOOT_OR_PROP,
    ACTOR,
    WALL_OCCLUDER,
    WORLD_VFX
}
