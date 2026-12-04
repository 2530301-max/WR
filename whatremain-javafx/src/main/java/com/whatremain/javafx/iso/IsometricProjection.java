package com.whatremain.javafx.iso;

import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.EntityView;
import com.whatremain.runtime.snapshot.TileView;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure mathematical 2:1 dimetric/isometric projection, inverse coordinate transformation,
 * elevation-aware tile/entity picking, and viewport frustum culling.
 *
 * <p>Zero {@code javafx.*} imports so all geometric invariants are unit-testable headlessly.
 */
public final class IsometricProjection {

    public static final double TILE_WIDTH = 64.0;
    public static final double TILE_HEIGHT = 32.0;
    public static final double HALF_TILE_WIDTH = TILE_WIDTH * 0.5;   // 32.0
    public static final double HALF_TILE_HEIGHT = TILE_HEIGHT * 0.5; // 16.0
    public static final double ELEVATION_STEP = 16.0;

    private static final double ENTITY_HITBOX_HALF_WIDTH = 18.0;
    private static final double ENTITY_HITBOX_HEIGHT = 52.0;
    private static final double ENTITY_HITBOX_FOOT_PAD = 6.0;

    private IsometricProjection() {
    }

    /**
     * Projects logical world coordinates (wx, wy, wz) into camera-independent isometric pixel space.
     *
     * <pre>
     * isoX = (wx - wy) * (TILE_WIDTH / 2)
     * isoY = (wx + wy) * (TILE_HEIGHT / 2) - wz * ELEVATION_STEP
     * </pre>
     */
    public static ScreenPoint worldToIso(double worldX, double worldY, double worldZ) {
        double isoX = (worldX - worldY) * HALF_TILE_WIDTH;
        double isoY = (worldX + worldY) * HALF_TILE_HEIGHT - worldZ * ELEVATION_STEP;
        return new ScreenPoint(isoX, isoY);
    }

    /**
     * Transforms camera-independent isometric pixel coordinates into viewport screen coordinates.
     */
    public static ScreenPoint isoToScreen(double isoX, double isoY, Camera2D camera) {
        Objects.requireNonNull(camera, "camera");
        double sx = (isoX - camera.getCamX()) * camera.getZoom() + camera.getViewportWidth() * 0.5;
        double sy = (isoY - camera.getCamY()) * camera.getZoom() + camera.getViewportHeight() * 0.5;
        return new ScreenPoint(sx, sy);
    }

    /**
     * Projects logical world coordinates directly into viewport screen coordinates.
     */
    public static ScreenPoint worldToScreen(double worldX, double worldY, double worldZ, Camera2D camera) {
        ScreenPoint iso = worldToIso(worldX, worldY, worldZ);
        return isoToScreen(iso.x(), iso.y(), camera);
    }

    /**
     * Projects the geometric center (col + 0.5, row + 0.5) of a discrete tile at a given elevation.
     */
    public static ScreenPoint tileCenterToScreen(int col, int row, double elevation, Camera2D camera) {
        return worldToScreen(col + 0.5, row + 0.5, elevation, camera);
    }

    /**
     * Inverse camera transform: converts viewport screen coordinates into isometric pixel space.
     */
    public static ScreenPoint screenToIso(double screenX, double screenY, Camera2D camera) {
        Objects.requireNonNull(camera, "camera");
        double isoX = (screenX - camera.getViewportWidth() * 0.5) / camera.getZoom() + camera.getCamX();
        double isoY = (screenY - camera.getViewportHeight() * 0.5) / camera.getZoom() + camera.getCamY();
        return new ScreenPoint(isoX, isoY);
    }

    /**
     * Inverse isometric projection on a horizontal plane of known elevation {@code worldZ}.
     */
    public static WorldPoint isoToWorld(double isoX, double isoY, double worldZ) {
        double adjustedIsoY = isoY + worldZ * ELEVATION_STEP;
        double u = isoX / HALF_TILE_WIDTH;
        double v = adjustedIsoY / HALF_TILE_HEIGHT;
        double worldX = (u + v) * 0.5;
        double worldY = (v - u) * 0.5;
        return new WorldPoint(worldX, worldY, worldZ);
    }

    /**
     * Full inverse transform: converts viewport screen coordinates (sx, sy) at known elevation {@code worldZ}
     * back into continuous logical world coordinates (wx, wy, wz).
     */
    public static WorldPoint screenToWorld(double screenX, double screenY, double worldZ, Camera2D camera) {
        ScreenPoint iso = screenToIso(screenX, screenY, camera);
        return isoToWorld(iso.x(), iso.y(), worldZ);
    }

    /**
     * Tests whether a screen pixel falls inside the top diamond of discrete tile (col, row) at {@code elevation}.
     */
    public static boolean isPointInsideTileDiamond(
            double screenX, double screenY, int col, int row, double elevation, Camera2D camera) {
        ScreenPoint center = tileCenterToScreen(col, row, elevation, camera);
        double halfW = HALF_TILE_WIDTH * camera.getZoom();
        double halfH = HALF_TILE_HEIGHT * camera.getZoom();
        double dx = Math.abs(screenX - center.x());
        double dy = Math.abs(screenY - center.y());
        return (dx / halfW + dy / halfH) <= 1.0 + 1e-9;
    }

    /**
     * Elevation-aware and front-occlusion-aware tile picking.
     * Evaluates tiles whose top diamond (or raised vertical cliff skirt) contains (screenX, screenY)
     * and returns the front-most visible tile according to Painter's Algorithm order.
     */
    public static Optional<TileView> pickTile(
            double screenX, double screenY, Collection<TileView> tiles, Camera2D camera) {
        Objects.requireNonNull(tiles, "tiles");
        Objects.requireNonNull(camera, "camera");
        if (tiles.isEmpty()) {
            return Optional.empty();
        }

        WorldPoint groundApprox = screenToWorld(screenX, screenY, 0.0, camera);
        int approxCol = (int) Math.floor(groundApprox.worldX());
        int approxRow = (int) Math.floor(groundApprox.worldY());

        TileView bestMatch = null;
        for (TileView tile : tiles) {
            // Fast spatial reject before projection math (covers raised skirts up to elevation 8)
            if (Math.abs(tile.col() - approxCol) > 6 || Math.abs(tile.row() - approxRow) > 6) {
                continue;
            }
            if (hitsTileSurfaceOrSkirt(screenX, screenY, tile, camera)) {
                if (bestMatch == null || isTileInFront(tile, bestMatch)) {
                    bestMatch = tile;
                }
            }
        }
        return Optional.ofNullable(bestMatch);
    }

    /**
     * Resolves the continuous world point under the cursor, honoring elevated tile surfaces when present
     * and falling back to the base plane (z = 0) otherwise.
     */
    public static WorldPoint pickWorldPoint(
            double screenX, double screenY, Collection<TileView> tiles, Camera2D camera) {
        Optional<TileView> pickedTile = pickTile(screenX, screenY, tiles, camera);
        if (pickedTile.isPresent()) {
            TileView tile = pickedTile.get();
            WorldPoint onPlane = screenToWorld(screenX, screenY, tile.elevation(), camera);
            double clampedX = Math.max(tile.col() + 0.01, Math.min(tile.col() + 0.99, onPlane.worldX()));
            double clampedY = Math.max(tile.row() + 0.01, Math.min(tile.row() + 0.99, onPlane.worldY()));
            return new WorldPoint(clampedX, clampedY, tile.elevation());
        }
        return screenToWorld(screenX, screenY, 0.0, camera);
    }

    /**
     * Picks the front-most targetable/interactable entity (ENEMY, NPC, or LOOT) whose screen-space
     * silhouette contains (screenX, screenY). Ignores dead entities and the player avatar itself.
     */
    public static Optional<EntityView> pickEntity(
            double screenX, double screenY, Collection<EntityView> entities, Camera2D camera) {
        Objects.requireNonNull(entities, "entities");
        Objects.requireNonNull(camera, "camera");
        if (entities.isEmpty()) {
            return Optional.empty();
        }

        List<EntityView> candidates = new ArrayList<>();
        for (EntityView entity : entities) {
            if (!entity.alive() || entity.kind() == EntityKind.PLAYER || entity.kind() == EntityKind.PROP) {
                continue;
            }
            ScreenPoint foot = worldToScreen(entity.worldX(), entity.worldY(), entity.worldZ(), camera);
            double zoom = camera.getZoom();
            double halfW = ENTITY_HITBOX_HALF_WIDTH * zoom;
            double topY = foot.y() - ENTITY_HITBOX_HEIGHT * zoom;
            double bottomY = foot.y() + ENTITY_HITBOX_FOOT_PAD * zoom;
            if (screenX >= foot.x() - halfW && screenX <= foot.x() + halfW
                    && screenY >= topY && screenY <= bottomY) {
                candidates.add(entity);
            }
        }

        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        // Front-most entity wins (descending worldX + worldY, then descending worldZ, then id)
        candidates.sort(Comparator
                .comparingDouble((EntityView e) -> e.worldX() + e.worldY())
                .thenComparingDouble(EntityView::worldZ)
                .thenComparingLong(EntityView::id)
                .reversed());
        return Optional.of(candidates.get(0));
    }

    /**
     * Computes the conservative visible grid range [minCol..maxCol, minRow..maxRow] intersecting
     * the camera viewport across elevations [0, maxElevation] plus a safety tile margin.
     */
    public static TileBounds computeVisibleTileBounds(
            Camera2D camera, int mapWidth, int mapHeight, int maxElevation, int marginTiles) {
        Objects.requireNonNull(camera, "camera");
        if (mapWidth <= 0 || mapHeight <= 0) {
            return new TileBounds(0, -1, 0, -1);
        }

        double vw = camera.getViewportWidth();
        double vh = camera.getViewportHeight();
        double[] cornerX = {0.0, vw, 0.0, vw};
        double[] cornerY = {0.0, 0.0, vh, vh};
        double[] elevations = maxElevation > 0 ? new double[]{0.0, maxElevation} : new double[]{0.0};

        double minWX = Double.POSITIVE_INFINITY;
        double maxWX = Double.NEGATIVE_INFINITY;
        double minWY = Double.POSITIVE_INFINITY;
        double maxWY = Double.NEGATIVE_INFINITY;

        for (double z : elevations) {
            for (int i = 0; i < 4; i++) {
                WorldPoint wp = screenToWorld(cornerX[i], cornerY[i], z, camera);
                minWX = Math.min(minWX, wp.worldX());
                maxWX = Math.max(maxWX, wp.worldX());
                minWY = Math.min(minWY, wp.worldY());
                maxWY = Math.max(maxWY, wp.worldY());
            }
        }

        int margin = Math.max(0, marginTiles);
        int minCol = Math.max(0, (int) Math.floor(minWX) - margin);
        int maxCol = Math.min(mapWidth - 1, (int) Math.floor(maxWX) + margin);
        int minRow = Math.max(0, (int) Math.floor(minWY) - margin);
        int maxRow = Math.min(mapHeight - 1, (int) Math.floor(maxWY) + margin);
        return new TileBounds(minCol, maxCol, minRow, maxRow);
    }

    private static boolean hitsTileSurfaceOrSkirt(
            double screenX, double screenY, TileView tile, Camera2D camera) {
        if (isPointInsideTileDiamond(screenX, screenY, tile.col(), tile.row(), tile.elevation(), camera)) {
            return true;
        }
        if (tile.elevation() <= 0) {
            return false;
        }
        // Check visible vertical front skirt between top diamond equator and base ground diamond bottom
        ScreenPoint topCenter = tileCenterToScreen(tile.col(), tile.row(), tile.elevation(), camera);
        double zoom = camera.getZoom();
        double halfW = HALF_TILE_WIDTH * zoom;
        double halfH = HALF_TILE_HEIGHT * zoom;
        double skirtHeight = tile.elevation() * ELEVATION_STEP * zoom;
        double dx = Math.abs(screenX - topCenter.x());
        if (dx > halfW) {
            return false;
        }
        double lowerEdgeAtTop = topCenter.y() + (1.0 - dx / halfW) * halfH;
        return screenY >= topCenter.y() && screenY <= lowerEdgeAtTop + skirtHeight;
    }

    private static boolean isTileInFront(TileView candidate, TileView currentBest) {
        int candDepth = candidate.col() + candidate.row();
        int bestDepth = currentBest.col() + currentBest.row();
        if (candDepth != bestDepth) {
            return candDepth > bestDepth;
        }
        if (candidate.elevation() != currentBest.elevation()) {
            return candidate.elevation() > currentBest.elevation();
        }
        return candidate.col() > currentBest.col();
    }
}
