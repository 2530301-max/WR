package com.whatremain.javafx.iso;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RenderQueueSorterTest {

    @Test
    void sortsBackToFrontByTopologicalWorldSumAndSubTilePrecision() {
        RenderableItem farNorth = RenderableItem.ofPoint(
                10L, RenderSubLayer.ACTOR, 2.0, 2.0, 0.0, false, "farNorth");
        RenderableItem midSubTileBack = RenderableItem.ofPoint(
                11L, RenderSubLayer.ACTOR, 4.2, 4.2, 0.0, false, "midBack");
        RenderableItem midSubTileFront = RenderableItem.ofPoint(
                12L, RenderSubLayer.ACTOR, 4.7, 4.3, 0.0, false, "midFront");
        RenderableItem nearSouth = RenderableItem.ofPoint(
                13L, RenderSubLayer.ACTOR, 6.0, 5.5, 0.0, false, "nearSouth");

        List<RenderableItem> sorted = RenderQueueSorter.sort(
                List.of(nearSouth, midSubTileFront, farNorth, midSubTileBack));

        assertEquals(List.of(10L, 11L, 12L, 13L),
                sorted.stream().map(RenderableItem::stableId).toList());
    }

    @Test
    void breaksEqualDepthTiesByElevationThenSubLayerThenStableId() {
        RenderableItem standingActor = RenderableItem.ofPoint(
                5L, RenderSubLayer.ACTOR, 3.5, 3.5, 1.0, false, "actor");
        RenderableItem actorShadow = RenderableItem.ofPoint(
                6L, RenderSubLayer.SHADOW, 3.5, 3.5, 1.0, false, "shadow");
        RenderableItem corpseUnderFeet = RenderableItem.ofPoint(
                7L, RenderSubLayer.CORPSE, 3.5, 3.5, 1.0, false, "corpse");
        RenderableItem baseColumnAtZ0 = RenderableItem.ofPoint(
                8L, RenderSubLayer.TERRAIN_BLOCK, 3.5, 3.5, 0.0, false, "columnZ0");
        RenderableItem secondActorHigherId = RenderableItem.ofPoint(
                9L, RenderSubLayer.ACTOR, 3.5, 3.5, 1.0, false, "actor2");

        List<RenderableItem> sorted = RenderQueueSorter.sort(List.of(
                secondActorHigherId, standingActor, corpseUnderFeet, actorShadow, baseColumnAtZ0));

        assertEquals(List.of(8L, 6L, 7L, 5L, 9L),
                sorted.stream().map(RenderableItem::stableId).toList());
    }

    @Test
    void multiTileFootprintUsesFrontCornerSoForegroundActorDrawsAfterStructure() {
        // 2x1 ruined altar spanning X=[4.0..6.0], Y=[4.0..5.0] -> frontDepth = 11.0
        RenderableItem ruinedAltar = RenderableItem.ofFootprint(
                100L, RenderSubLayer.LOOT_OR_PROP, 4.0, 4.0, 6.0, 5.0, 0.0, true, "altar");
        // Actor standing behind the altar at (3.8, 4.2) -> depth = 8.0 (drawn BEFORE altar)
        RenderableItem actorBehind = RenderableItem.ofPoint(
                101L, RenderSubLayer.ACTOR, 3.8, 4.2, 0.0, false, "behind");
        // Actor standing in front of the altar's south-east corner at (6.1, 5.1) -> depth = 11.2 (drawn AFTER altar)
        RenderableItem actorInFront = RenderableItem.ofPoint(
                102L, RenderSubLayer.ACTOR, 6.1, 5.1, 0.0, false, "inFront");

        List<RenderableItem> sorted = RenderQueueSorter.sort(
                List.of(actorInFront, ruinedAltar, actorBehind));

        assertEquals(List.of(101L, 100L, 102L),
                sorted.stream().map(RenderableItem::stableId).toList());
    }

    @Test
    void comparatorRemainsDeterministicAcrossRandomShuffles() {
        List<RenderableItem> base = new ArrayList<>();
        Random rng = new Random(42L);
        for (int i = 0; i < 80; i++) {
            double wx = rng.nextInt(10) + rng.nextDouble() * 1e-5;
            double wy = rng.nextInt(10) + rng.nextDouble() * 1e-5;
            RenderSubLayer layer = RenderSubLayer.values()[i % RenderSubLayer.values().length];
            base.add(RenderableItem.ofPoint(i + 1L, layer, wx, wy, i % 3, false, null));
        }

        List<Long> expectedOrder = RenderQueueSorter.sort(base).stream()
                .map(RenderableItem::stableId)
                .toList();

        for (int trial = 0; trial < 10; trial++) {
            List<RenderableItem> copy = new ArrayList<>(base);
            Collections.shuffle(copy, rng);
            List<Long> actualOrder = RenderQueueSorter.sort(copy).stream()
                    .map(RenderableItem::stableId)
                    .toList();
            assertEquals(expectedOrder, actualOrder);
        }
    }

    @Test
    void wallCutawayEvaluatorFadesForegroundOccluderOverPlayerAndKeepsBackgroundOpaque() {
        double playerWX = 5.5;
        double playerWY = 5.5;

        // Tall wall directly south-east in front of player (6.5, 6.5) -> isoX identical, 32px lower
        RenderableItem frontWall = RenderableItem.ofFootprint(
                200L, RenderSubLayer.WALL_OCCLUDER, 6.0, 6.0, 7.0, 7.0, 0.0, true, "frontWall");
        double frontAlpha = WallCutawayEvaluator.computeAlpha(frontWall, playerWX, playerWY, 0.0);
        assertTrue(frontAlpha < 0.65 && frontAlpha >= WallCutawayEvaluator.MIN_CUTAWAY_ALPHA,
                "Foreground occluding wall should become translucent, got alpha=" + frontAlpha);

        // Tall wall behind player (4.5, 4.5) must stay 100% opaque
        RenderableItem backWall = RenderableItem.ofFootprint(
                201L, RenderSubLayer.WALL_OCCLUDER, 4.0, 4.0, 5.0, 5.0, 0.0, true, "backWall");
        assertEquals(1.0, WallCutawayEvaluator.computeAlpha(backWall, playerWX, playerWY, 0.0), 1e-6);

        // Distant wall outside cutaway radius must stay 100% opaque
        RenderableItem farWall = RenderableItem.ofFootprint(
                202L, RenderSubLayer.WALL_OCCLUDER, 12.0, 12.0, 13.0, 13.0, 0.0, true, "farWall");
        assertEquals(1.0, WallCutawayEvaluator.computeAlpha(farWall, playerWX, playerWY, 0.0), 1e-6);
    }
}
