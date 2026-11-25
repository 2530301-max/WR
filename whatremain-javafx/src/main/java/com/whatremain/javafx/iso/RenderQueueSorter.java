package com.whatremain.javafx.iso;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Deterministic, strictly transitive Painter's Algorithm sorter for 2D isometric scenes.
 *
 * <p>Sort order (back-to-front):
 * <ol>
 *   <li>Quantized topological front depth {@code maxWorldX + maxWorldY} ascending</li>
 *   <li>Quantized elevation {@code worldZ} ascending</li>
 *   <li>{@link RenderSubLayer} ordinal ascending (ground/shadows/corpses before standing actors/walls)</li>
 *   <li>Quantized transverse axis {@code minWorldX - minWorldY} ascending (left-to-right)</li>
 *   <li>{@code stableId} ascending (eliminates frame-to-frame Z-fighting flicker)</li>
 * </ol>
 */
public final class RenderQueueSorter {

    private static final double QUANTIZATION_SCALE = 10_000.0;

    public static final Comparator<RenderableItem> COMPARATOR = (a, b) -> {
        int cmpDepth = Long.compare(quantize(a.frontDepth()), quantize(b.frontDepth()));
        if (cmpDepth != 0) {
            return cmpDepth;
        }
        int cmpZ = Long.compare(quantize(a.worldZ()), quantize(b.worldZ()));
        if (cmpZ != 0) {
            return cmpZ;
        }
        int cmpLayer = Integer.compare(a.subLayer().ordinal(), b.subLayer().ordinal());
        if (cmpLayer != 0) {
            return cmpLayer;
        }
        int cmpTransverse = Long.compare(quantize(a.transverseKey()), quantize(b.transverseKey()));
        if (cmpTransverse != 0) {
            return cmpTransverse;
        }
        return Long.compare(a.stableId(), b.stableId());
    };

    private RenderQueueSorter() {
    }

    /**
     * Returns a new depth-sorted list ordered from background (drawn first) to foreground (drawn last).
     */
    public static List<RenderableItem> sort(Collection<RenderableItem> items) {
        Objects.requireNonNull(items, "items");
        List<RenderableItem> sorted = new ArrayList<>(items);
        sorted.sort(COMPARATOR);
        return sorted;
    }

    private static long quantize(double value) {
        return Math.round(value * QUANTIZATION_SCALE);
    }
}
