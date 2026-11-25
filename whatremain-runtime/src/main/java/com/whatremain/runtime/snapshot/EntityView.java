package com.whatremain.runtime.snapshot;

/**
 * Immutable read-model of a world entity for 2D isometric depth-sorting and rendering.
 */
public record EntityView(
        long id,
        String archetypeId,
        String displayName,
        EntityKind kind,
        double worldX,
        double worldY,
        double worldZ,
        FacingDirection facing,
        ActionState actionState,
        int hp,
        int maxHp,
        boolean alive
) {
}
