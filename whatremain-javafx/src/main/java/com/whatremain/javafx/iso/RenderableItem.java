package com.whatremain.javafx.iso;

import java.util.Objects;

/**
 * Lightweight descriptor of an element participating in isometric Painter's Algorithm depth sorting.
 * Supports both point-anchored entities and multi-tile AABB footprints.
 */
public record RenderableItem(
        long stableId,
        RenderSubLayer subLayer,
        double minWorldX,
        double minWorldY,
        double maxWorldX,
        double maxWorldY,
        double worldZ,
        boolean occluder,
        Object payload
) {

    public RenderableItem {
        Objects.requireNonNull(subLayer, "subLayer");
        if (maxWorldX < minWorldX || maxWorldY < minWorldY) {
            throw new IllegalArgumentException("Invalid footprint bounds: max must be >= min");
        }
    }

    public static RenderableItem ofPoint(
            long stableId,
            RenderSubLayer subLayer,
            double worldX,
            double worldY,
            double worldZ,
            boolean occluder,
            Object payload) {
        return new RenderableItem(
                stableId, subLayer, worldX, worldY, worldX, worldY, worldZ, occluder, payload);
    }

    public static RenderableItem ofFootprint(
            long stableId,
            RenderSubLayer subLayer,
            double minWorldX,
            double minWorldY,
            double maxWorldX,
            double maxWorldY,
            double worldZ,
            boolean occluder,
            Object payload) {
        return new RenderableItem(
                stableId, subLayer, minWorldX, minWorldY, maxWorldX, maxWorldY, worldZ, occluder, payload);
    }

    /**
     * Topological Painter's depth key: front-most corner (maxWorldX + maxWorldY).
     * Smaller values lie further back (North) and are drawn first; larger values lie closer to viewer (South).
     */
    public double frontDepth() {
        return maxWorldX + maxWorldY;
    }

    public double centerWorldX() {
        return (minWorldX + maxWorldX) * 0.5;
    }

    public double centerWorldY() {
        return (minWorldY + maxWorldY) * 0.5;
    }

    /**
     * Horizontal left-to-right tie-breaker in isometric projection (minWorldX - minWorldY).
     */
    public double transverseKey() {
        return minWorldX - minWorldY;
    }
}
