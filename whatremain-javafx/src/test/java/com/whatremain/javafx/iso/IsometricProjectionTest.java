package com.whatremain.javafx.iso;

import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.EntityView;
import com.whatremain.runtime.snapshot.FacingDirection;
import com.whatremain.runtime.snapshot.TileView;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IsometricProjectionTest {

    private static final double EPS = 1e-6;

    @Test
    void cardinalWorldAxesProjectToExpectedDimetricVectors() {
        ScreenPoint origin = IsometricProjection.worldToIso(0.0, 0.0, 0.0);
        assertEquals(0.0, origin.x(), EPS);
        assertEquals(0.0, origin.y(), EPS);

        // +1 worldX -> South-East (+32, +16)
        ScreenPoint plusX = IsometricProjection.worldToIso(1.0, 0.0, 0.0);
        assertEquals(32.0, plusX.x(), EPS);
        assertEquals(16.0, plusX.y(), EPS);

        // +1 worldY -> South-West (-32, +16)
        ScreenPoint plusY = IsometricProjection.worldToIso(0.0, 1.0, 0.0);
        assertEquals(-32.0, plusY.x(), EPS);
        assertEquals(16.0, plusY.y(), EPS);

        // +2 worldZ -> straight Up (0, -32)
        ScreenPoint plusZ = IsometricProjection.worldToIso(0.0, 0.0, 2.0);
        assertEquals(0.0, plusZ.x(), EPS);
        assertEquals(-32.0, plusZ.y(), EPS);
    }

    @Test
    void worldToScreenAndScreenToWorldRoundTripAcrossCameraTransforms() {
        Camera2D camera = new Camera2D(120.5, -45.25, 1.65, 1280.0, 720.0);

        double[][] samples = {
                {0.0, 0.0, 0.0},
                {7.35, 4.80, 0.0},
                {12.125, 19.875, 2.0},
                {-3.5, 8.25, 1.5}
        };

        for (double[] sample : samples) {
            double wx = sample[0];
            double wy = sample[1];
            double wz = sample[2];

            ScreenPoint screen = IsometricProjection.worldToScreen(wx, wy, wz, camera);
            WorldPoint recovered = IsometricProjection.screenToWorld(screen.x(), screen.y(), wz, camera);

            assertEquals(wx, recovered.worldX(), EPS);
            assertEquals(wy, recovered.worldY(), EPS);
            assertEquals(wz, recovered.worldZ(), EPS);
        }
    }

    @Test
    void zoomAtScreenPointKeepsWorldCoordinateAnchoredUnderCursor() {
        Camera2D camera = new Camera2D(0.0, 0.0, 1.0, 1280.0, 720.0);
        camera.centerOnWorld(6.5, 6.5, 0.0);

        double cursorX = 910.0;
        double cursorY = 245.0;
        WorldPoint beforeZoom = IsometricProjection.screenToWorld(cursorX, cursorY, 0.0, camera);

        camera.zoomAtScreenPoint(1.5, cursorX, cursorY);
        assertEquals(1.5, camera.getZoom(), EPS);

        WorldPoint afterZoom = IsometricProjection.screenToWorld(cursorX, cursorY, 0.0, camera);
        assertEquals(beforeZoom.worldX(), afterZoom.worldX(), EPS);
        assertEquals(beforeZoom.worldY(), afterZoom.worldY(), EPS);

        // Clamping bounds check
        camera.zoomAtScreenPoint(100.0, cursorX, cursorY);
        assertEquals(Camera2D.MAX_ZOOM, camera.getZoom(), EPS);
        camera.zoomAtScreenPoint(0.01, cursorX, cursorY);
        assertEquals(Camera2D.MIN_ZOOM, camera.getZoom(), EPS);
    }

    @Test
    void panByScreenDeltaShiftsProjectedPointByExactPixelOffset() {
        Camera2D camera = new Camera2D(0.0, 0.0, 1.25, 1024.0, 768.0);
        ScreenPoint initial = IsometricProjection.worldToScreen(3.0, 5.0, 1.0, camera);

        camera.panByScreenDelta(80.0, -40.0);
        ScreenPoint panned = IsometricProjection.worldToScreen(3.0, 5.0, 1.0, camera);

        assertEquals(initial.x() + 80.0, panned.x(), EPS);
        assertEquals(initial.y() - 40.0, panned.y(), EPS);
    }

    @Test
    void elevationAwarePickTilePrefersRaisedForegroundTileOverOccludedGroundBehindIt() {
        Camera2D camera = new Camera2D(800.0, 600.0);
        camera.centerOnWorld(5.0, 5.0, 0.0);

        List<TileView> tiles = new ArrayList<>();
        for (int r = 0; r < 10; r++) {
            for (int c = 0; c < 10; c++) {
                int elev = (c == 5 && r == 5) ? 2 : 0;
                tiles.add(new TileView(c, r, elev, elev > 0 ? "elevated_rock" : "ash_wasteland", true, false));
            }
        }

        // At z = 2 (shift -32px up), tile (5, 5)'s top center projects to the exact same screen pixel
        // where ground tile (4, 4) at z = 0 sits!
        ScreenPoint raisedCenter = IsometricProjection.tileCenterToScreen(5, 5, 2.0, camera);
        ScreenPoint occludedGroundCenter = IsometricProjection.tileCenterToScreen(4, 4, 0.0, camera);
        assertEquals(occludedGroundCenter.x(), raisedCenter.x(), EPS);
        assertEquals(occludedGroundCenter.y(), raisedCenter.y(), EPS);

        Optional<TileView> picked = IsometricProjection.pickTile(
                raisedCenter.x(), raisedCenter.y(), tiles, camera);
        assertTrue(picked.isPresent());
        assertEquals(5, picked.get().col());
        assertEquals(5, picked.get().row());
        assertEquals(2, picked.get().elevation());
    }

    @Test
    void pickEntitySelectsFrontMostAliveTargetAndIgnoresDeadOrPlayer() {
        Camera2D camera = new Camera2D(800.0, 600.0);
        camera.centerOnWorld(4.0, 4.0, 0.0);

        EntityView player = new EntityView(
                1L, "survivor", "Survivor", EntityKind.PLAYER,
                4.2, 4.2, 0.0, FacingDirection.S, ActionState.IDLE, 100, 100, true);
        EntityView backGhoul = new EntityView(
                2L, "ghoul", "Back Ghoul", EntityKind.ENEMY,
                4.0, 4.0, 0.0, FacingDirection.S, ActionState.IDLE, 40, 40, true);
        EntityView frontGhoul = new EntityView(
                3L, "ghoul", "Front Ghoul", EntityKind.ENEMY,
                4.15, 4.15, 0.0, FacingDirection.N, ActionState.ATTACKING, 40, 40, true);
        EntityView deadFrontRaider = new EntityView(
                4L, "raider", "Dead Raider", EntityKind.ENEMY,
                4.3, 4.3, 0.0, FacingDirection.S, ActionState.DEAD, 0, 50, false);

        ScreenPoint clickOnOverlap = IsometricProjection.worldToScreen(4.1, 4.1, 0.0, camera);
        Optional<EntityView> picked = IsometricProjection.pickEntity(
                clickOnOverlap.x(), clickOnOverlap.y() - 18.0,
                List.of(player, backGhoul, frontGhoul, deadFrontRaider),
                camera);

        assertTrue(picked.isPresent());
        assertEquals(3L, picked.get().id());
    }

    @Test
    void computeVisibleTileBoundsCullsLargeMapToViewportRegion() {
        Camera2D camera = new Camera2D(0.0, 0.0, 1.5, 640.0, 360.0);
        camera.centerOnWorld(50.5, 50.5, 0.0);

        TileBounds bounds = IsometricProjection.computeVisibleTileBounds(camera, 100, 100, 2, 2);
        assertFalse(bounds.isEmpty());
        assertTrue(bounds.contains(50, 50));
        assertTrue(bounds.tileCount() < 2_500, "Frustum culling must prune offscreen tiles on 100x100 map");
        assertTrue(bounds.minCol() > 20 && bounds.maxCol() < 80);
        assertTrue(bounds.minRow() > 20 && bounds.maxRow() < 80);
    }
}
