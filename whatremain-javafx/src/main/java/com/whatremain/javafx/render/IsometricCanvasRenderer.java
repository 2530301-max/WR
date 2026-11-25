package com.whatremain.javafx.render;

import com.whatremain.javafx.asset.SpriteFrame;
import com.whatremain.javafx.asset.VisualAssetManager;
import com.whatremain.javafx.input.JavaFxInputController;
import com.whatremain.javafx.iso.Camera2D;
import com.whatremain.javafx.iso.IsometricProjection;
import com.whatremain.javafx.iso.RenderQueueSorter;
import com.whatremain.javafx.iso.RenderSubLayer;
import com.whatremain.javafx.iso.RenderableItem;
import com.whatremain.javafx.iso.ScreenPoint;
import com.whatremain.javafx.iso.TileBounds;
import com.whatremain.javafx.iso.WallCutawayEvaluator;
import com.whatremain.kernel.event.GameEvent;
import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.EntityView;
import com.whatremain.runtime.snapshot.TileView;
import com.whatremain.runtime.snapshot.WorldSnapshot;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immediate-mode 2D isometric world renderer executing Layers 0 through 4 on {@link Canvas}:
 * <ol start="0">
 *   <li>Background post-apocalyptic void gradient</li>
 *   <li>Chunk-cached terrain layer ({@link TerrainChunkCache}) with frustum culling</li>
 *   <li>Ground decals, tactical hover diamond, and actor selection/threat rings</li>
 *   <li>Painter's Algorithm depth-sorted walls, props, shadows, and directional sprites with wall cutaway</li>
 *   <li>World-space diegetic health bars, hover nameplates, and {@link FloatingCombatText} from {@link GameEvent}s</li>
 * </ol>
 */
public final class IsometricCanvasRenderer {

    private static final LinearGradient VOID_GRADIENT = new LinearGradient(
            0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0.0, Color.web("#0d0f13")),
            new Stop(1.0, Color.web("#181319")));

    private static final Font NAMEPLATE_FONT = Font.font("Consolas", FontWeight.BOLD, 12);
    private static final Font FLOATING_FONT = Font.font("Consolas", FontWeight.BOLD, 13);

    private final VisualAssetManager assets;
    private final TerrainChunkCache chunkCache = new TerrainChunkCache();
    private final List<FloatingCombatText> floatingTexts = new ArrayList<>();

    public IsometricCanvasRenderer(VisualAssetManager assets) {
        this.assets = Objects.requireNonNull(assets, "assets");
    }

    public void ingestEvents(List<GameEvent> events, WorldSnapshot currentSnapshot) {
        if (events == null || events.isEmpty() || currentSnapshot == null) {
            return;
        }
        EntityView player = findPlayer(currentSnapshot.entities());
        double anchorX = player != null ? player.worldX() : currentSnapshot.mapWidth() * 0.5;
        double anchorY = player != null ? player.worldY() : currentSnapshot.mapHeight() * 0.5;
        double anchorZ = player != null ? player.worldZ() : 0.0;

        int offsetIdx = 0;
        for (GameEvent event : events) {
            assets.onGameEvent(event);
            String summary = summarizeEventForWorld(event);
            if (summary != null) {
                Color color = chooseEventColor(event);
                double jitterX = ((offsetIdx % 3) - 1) * 0.22;
                floatingTexts.add(new FloatingCombatText(
                        summary, color, anchorX + jitterX, anchorY, anchorZ + 1.4, 1.35));
                offsetIdx++;
            }
        }
    }

    public void render(
            Canvas canvas,
            WorldSnapshot previousSnapshot,
            WorldSnapshot currentSnapshot,
            double interpolationAlpha,
            double frameDeltaSeconds,
            Camera2D camera,
            JavaFxInputController input) {
        Objects.requireNonNull(canvas, "canvas");
        Objects.requireNonNull(camera, "camera");
        if (currentSnapshot == null) {
            return;
        }

        double vw = canvas.getWidth();
        double vh = canvas.getHeight();
        if (vw <= 1.0 || vh <= 1.0) {
            return;
        }
        camera.setViewportSize(vw, vh);

        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setImageSmoothing(false);

        Map<Long, EntityView> prevById = indexEntities(previousSnapshot);
        EntityView currentPlayer = findPlayer(currentSnapshot.entities());
        double playerWX = currentPlayer != null
                ? interpolatedX(currentPlayer, prevById.get(currentPlayer.id()), interpolationAlpha)
                : currentSnapshot.mapWidth() * 0.5;
        double playerWY = currentPlayer != null
                ? interpolatedY(currentPlayer, prevById.get(currentPlayer.id()), interpolationAlpha)
                : currentSnapshot.mapHeight() * 0.5;
        double playerWZ = currentPlayer != null
                ? interpolatedZ(currentPlayer, prevById.get(currentPlayer.id()), interpolationAlpha)
                : 0.0;

        if (currentPlayer != null) {
            camera.smoothFollowWorld(playerWX, playerWY, playerWZ, 0.16);
        }

        int maxElevation = computeMaxElevation(currentSnapshot.tiles());
        TileBounds visibleBounds = IsometricProjection.computeVisibleTileBounds(
                camera, currentSnapshot.mapWidth(), currentSnapshot.mapHeight(), maxElevation, 3);

        Optional<EntityView> hoveredEntity = (input != null && input.isPointerInsideCanvas())
                ? IsometricProjection.pickEntity(
                        input.getHoverScreenX(), input.getHoverScreenY(), currentSnapshot.entities(), camera)
                : Optional.empty();
        Optional<TileView> hoveredTile = (input != null && input.isPointerInsideCanvas() && hoveredEntity.isEmpty())
                ? IsometricProjection.pickTile(
                        input.getHoverScreenX(), input.getHoverScreenY(), currentSnapshot.tiles(), camera)
                : Optional.empty();

        // Layer 0: Background Void
        gc.setFill(VOID_GRADIENT);
        gc.fillRect(0, 0, vw, vh);

        // Layer 1: Cached Terrain Chunks + Frustum Culling
        renderLayer1TerrainChunks(gc, currentSnapshot, visibleBounds, camera);

        // Layer 2: Ground Decals, Tactical Tile Highlight & Foot Selection Rings
        renderLayer2GroundDecals(gc, currentSnapshot, prevById, interpolationAlpha, hoveredTile.orElse(null),
                hoveredEntity.orElse(null), camera);

        // Layer 3: Depth-Sorted Walls, Props, Drop Shadows & Dynamic Sprites + Wall Cutaway
        renderLayer3DepthSortedScene(
                gc, currentSnapshot, prevById, interpolationAlpha, visibleBounds,
                playerWX, playerWY, playerWZ, camera);

        // Layer 4: World-Space Diegetic Health Bars, Hover Nameplates & Floating Combat Text
        renderLayer4WorldOverlays(
                gc, currentSnapshot, prevById, interpolationAlpha, hoveredEntity.orElse(null),
                frameDeltaSeconds, camera);
    }

    private void renderLayer1TerrainChunks(
            GraphicsContext gc,
            WorldSnapshot snapshot,
            TileBounds visibleBounds,
            Camera2D camera) {
        List<TerrainChunkCache.CachedChunk> chunks = chunkCache.resolveVisibleChunks(
                snapshot.tiles(), snapshot.mapWidth(), snapshot.mapHeight(), visibleBounds, assets);
        double zoom = camera.getZoom();
        for (TerrainChunkCache.CachedChunk chunk : chunks) {
            ScreenPoint topLeft = IsometricProjection.isoToScreen(chunk.originIsoX(), chunk.originIsoY(), camera);
            gc.drawImage(
                    chunk.image(),
                    topLeft.x(),
                    topLeft.y(),
                    chunk.widthPx() * zoom,
                    chunk.heightPx() * zoom);
        }
    }

    private void renderLayer2GroundDecals(
            GraphicsContext gc,
            WorldSnapshot snapshot,
            Map<Long, EntityView> prevById,
            double alpha,
            TileView hoveredTile,
            EntityView hoveredEntity,
            Camera2D camera) {
        if (hoveredTile != null) {
            Color stroke = hoveredTile.walkable() ? Color.web("#5eead4", 0.78) : Color.web("#f87171", 0.78);
            Color fill = hoveredTile.walkable() ? Color.web("#5eead4", 0.14) : Color.web("#f87171", 0.16);
            drawTileDiamond(gc, hoveredTile.col(), hoveredTile.row(), hoveredTile.elevation(), camera, fill, stroke);
        }

        double zoom = camera.getZoom();
        for (EntityView entity : snapshot.entities()) {
            if (!entity.alive() || entity.kind() == EntityKind.PROP) {
                continue;
            }
            EntityView prev = prevById.get(entity.id());
            double wx = interpolatedX(entity, prev, alpha);
            double wy = interpolatedY(entity, prev, alpha);
            double wz = interpolatedZ(entity, prev, alpha);
            ScreenPoint foot = IsometricProjection.worldToScreen(wx, wy, wz, camera);

            boolean isHovered = hoveredEntity != null && hoveredEntity.id() == entity.id();
            Color ringColor = switch (entity.kind()) {
                case PLAYER -> Color.web("#f5b942", 0.75);
                case ENEMY -> Color.web("#ef4444", isHovered ? 0.95 : 0.62);
                case NPC -> Color.web("#38bdf8", isHovered ? 0.95 : 0.62);
                case LOOT -> Color.web("#eab308", isHovered ? 0.95 : 0.65);
                default -> Color.TRANSPARENT;
            };
            double rx = (isHovered ? 18.0 : 14.0) * zoom;
            double ry = (isHovered ? 9.0 : 7.0) * zoom;
            gc.setStroke(ringColor);
            gc.setLineWidth(isHovered ? 2.2 : 1.4);
            gc.strokeOval(foot.x() - rx, foot.y() - ry, rx * 2.0, ry * 2.0);
        }
    }

    private void renderLayer3DepthSortedScene(
            GraphicsContext gc,
            WorldSnapshot snapshot,
            Map<Long, EntityView> prevById,
            double alpha,
            TileBounds visibleBounds,
            double playerWX,
            double playerWY,
            double playerWZ,
            Camera2D camera) {
        List<RenderableItem> renderQueue = new ArrayList<>();

        // Sight-blocking vertical wall columns within visible bounds
        long wallBaseId = 1_000_000L;
        for (TileView tile : snapshot.tiles()) {
            if (!tile.blocksSight() || !visibleBounds.contains(tile.col(), tile.row())) {
                continue;
            }
            long id = wallBaseId + (long) tile.row() * 10_000L + tile.col();
            renderQueue.add(RenderableItem.ofFootprint(
                    id,
                    RenderSubLayer.WALL_OCCLUDER,
                    tile.col(),
                    tile.row(),
                    tile.col() + 1.0,
                    tile.row() + 1.0,
                    tile.elevation(),
                    true,
                    tile));
        }

        // Dynamic entities & props
        for (EntityView entity : snapshot.entities()) {
            EntityView prev = prevById.get(entity.id());
            double wx = interpolatedX(entity, prev, alpha);
            double wy = interpolatedY(entity, prev, alpha);
            double wz = interpolatedZ(entity, prev, alpha);

            RenderSubLayer subLayer = !entity.alive() || entity.actionState() == ActionState.DEAD
                    ? RenderSubLayer.CORPSE
                    : (entity.kind() == EntityKind.LOOT || entity.kind() == EntityKind.PROP)
                    ? RenderSubLayer.LOOT_OR_PROP
                    : RenderSubLayer.ACTOR;
            boolean isOccluder = entity.kind() == EntityKind.PROP;
            renderQueue.add(RenderableItem.ofPoint(
                    entity.id(), subLayer, wx, wy, wz, isOccluder, entity));
        }

        List<RenderableItem> sorted = RenderQueueSorter.sort(renderQueue);
        double zoom = camera.getZoom();

        for (RenderableItem item : sorted) {
            if (item.payload() instanceof TileView wallTile) {
                double cutawayAlpha = WallCutawayEvaluator.computeAlpha(item, playerWX, playerWY, playerWZ);
                SpriteFrame frame = assets.resolveWallBlock(wallTile.terrainId(), wallTile.elevation());
                ScreenPoint anchor = IsometricProjection.tileCenterToScreen(
                        wallTile.col(), wallTile.row(), wallTile.elevation(), camera);
                if (cutawayAlpha < 0.999) {
                    gc.setGlobalAlpha(cutawayAlpha);
                }
                drawSpriteFrame(gc, frame, anchor.x(), anchor.y(), zoom);
                if (cutawayAlpha < 0.999) {
                    gc.setGlobalAlpha(1.0);
                }
            } else if (item.payload() instanceof EntityView entity) {
                ScreenPoint foot = IsometricProjection.worldToScreen(
                        item.centerWorldX(), item.centerWorldY(), item.worldZ(), camera);

                // Elliptical drop shadow anchored on ground plane
                if (entity.alive()) {
                    double sw = 13.0 * zoom;
                    double sh = 6.5 * zoom;
                    gc.setFill(Color.rgb(0, 0, 0, 0.42));
                    gc.fillOval(foot.x() - sw, foot.y() - sh, sw * 2.0, sh * 2.0);
                }

                SpriteFrame frame = assets.resolveEntitySprite(
                        entity.archetypeId(),
                        entity.kind(),
                        entity.facing(),
                        entity.actionState(),
                        snapshot.tickNumber());
                drawSpriteFrame(gc, frame, foot.x(), foot.y(), zoom);
            }
        }
    }

    private void renderLayer4WorldOverlays(
            GraphicsContext gc,
            WorldSnapshot snapshot,
            Map<Long, EntityView> prevById,
            double alpha,
            EntityView hoveredEntity,
            double frameDeltaSeconds,
            Camera2D camera) {
        double zoom = camera.getZoom();

        // World-space health bars above damaged actors or hovered target
        for (EntityView entity : snapshot.entities()) {
            if (!entity.alive() || entity.maxHp() <= 0 || entity.kind() == EntityKind.LOOT || entity.kind() == EntityKind.PROP) {
                continue;
            }
            boolean isHovered = hoveredEntity != null && hoveredEntity.id() == entity.id();
            if (entity.hp() >= entity.maxHp() && !isHovered && entity.kind() != EntityKind.PLAYER) {
                continue;
            }

            EntityView prev = prevById.get(entity.id());
            double wx = interpolatedX(entity, prev, alpha);
            double wy = interpolatedY(entity, prev, alpha);
            double wz = interpolatedZ(entity, prev, alpha);
            ScreenPoint foot = IsometricProjection.worldToScreen(wx, wy, wz, camera);

            double barW = 36.0;
            double barH = 5.0;
            double bx = foot.x() - barW * 0.5;
            double by = foot.y() - 56.0 * zoom;
            double ratio = Math.max(0.0, Math.min(1.0, (double) entity.hp() / entity.maxHp()));

            gc.setFill(Color.web("#111317", 0.85));
            gc.fillRect(bx - 1, by - 1, barW + 2, barH + 2);
            Color fill = entity.kind() == EntityKind.PLAYER
                    ? Color.web("#22c55e")
                    : entity.kind() == EntityKind.ENEMY
                    ? Color.web("#ef4444")
                    : Color.web("#38bdf8");
            gc.setFill(fill);
            gc.fillRect(bx, by, barW * ratio, barH);
        }

        // Contextual hover nameplate
        if (hoveredEntity != null) {
            ScreenPoint foot = IsometricProjection.worldToScreen(
                    hoveredEntity.worldX(), hoveredEntity.worldY(), hoveredEntity.worldZ(), camera);
            String actionHint = switch (hoveredEntity.kind()) {
                case ENEMY -> " [Atacar]";
                case NPC -> " [Hablar]";
                case LOOT -> " [Saquear]";
                default -> "";
            };
            String label = hoveredEntity.displayName() + actionHint;
            gc.setFont(NAMEPLATE_FONT);
            gc.setTextAlign(TextAlignment.CENTER);
            double labelY = foot.y() - 66.0 * zoom;
            gc.setFill(Color.web("#090b0e", 0.82));
            double boxW = Math.max(84.0, label.length() * 7.4);
            gc.fillRoundRect(foot.x() - boxW * 0.5, labelY - 13.0, boxW, 18.0, 6.0, 6.0);
            gc.setFill(Color.web("#f3ead8"));
            gc.fillText(label, foot.x(), labelY);
        }

        // Floating combat & interaction texts driven by GameEvents
        if (!floatingTexts.isEmpty()) {
            gc.setFont(FLOATING_FONT);
            gc.setTextAlign(TextAlignment.CENTER);
            Iterator<FloatingCombatText> it = floatingTexts.iterator();
            while (it.hasNext()) {
                FloatingCombatText fct = it.next();
                if (!fct.advance(frameDeltaSeconds)) {
                    it.remove();
                    continue;
                }
                ScreenPoint anchor = IsometricProjection.worldToScreen(
                        fct.getWorldX(), fct.getWorldY(), fct.getWorldZ(), camera);
                double y = anchor.y() - fct.verticalRisePixels();
                gc.setGlobalAlpha(fct.opacity());
                gc.setFill(Color.BLACK);
                gc.fillText(fct.getText(), anchor.x() + 1.0, y + 1.0);
                gc.setFill(fct.getColor());
                gc.fillText(fct.getText(), anchor.x(), y);
            }
            gc.setGlobalAlpha(1.0);
        }
    }

    private static void drawSpriteFrame(
            GraphicsContext gc, SpriteFrame frame, double screenAnchorX, double screenAnchorY, double zoom) {
        double destW = frame.srcW() * zoom;
        double destH = frame.srcH() * zoom;
        double destX = screenAnchorX - frame.pivotX() * zoom;
        double destY = screenAnchorY - frame.pivotY() * zoom;
        gc.drawImage(
                frame.atlasImage(),
                frame.srcX(), frame.srcY(), frame.srcW(), frame.srcH(),
                destX, destY, destW, destH);
    }

    private static void drawTileDiamond(
            GraphicsContext gc,
            int col,
            int row,
            double elevation,
            Camera2D camera,
            Color fill,
            Color stroke) {
        ScreenPoint n = IsometricProjection.worldToScreen(col, row, elevation, camera);
        ScreenPoint e = IsometricProjection.worldToScreen(col + 1.0, row, elevation, camera);
        ScreenPoint s = IsometricProjection.worldToScreen(col + 1.0, row + 1.0, elevation, camera);
        ScreenPoint w = IsometricProjection.worldToScreen(col, row + 1.0, elevation, camera);

        double[] xs = {n.x(), e.x(), s.x(), w.x()};
        double[] ys = {n.y(), e.y(), s.y(), w.y()};
        gc.setFill(fill);
        gc.fillPolygon(xs, ys, 4);
        gc.setStroke(stroke);
        gc.setLineWidth(1.6);
        gc.strokePolygon(xs, ys, 4);
    }

    private static EntityView findPlayer(List<EntityView> entities) {
        if (entities == null) {
            return null;
        }
        for (EntityView e : entities) {
            if (e.kind() == EntityKind.PLAYER) {
                return e;
            }
        }
        return null;
    }

    private static Map<Long, EntityView> indexEntities(WorldSnapshot snapshot) {
        if (snapshot == null || snapshot.entities() == null) {
            return Map.of();
        }
        Map<Long, EntityView> map = new HashMap<>(snapshot.entities().size() * 2);
        for (EntityView e : snapshot.entities()) {
            map.put(e.id(), e);
        }
        return map;
    }

    private static int computeMaxElevation(List<TileView> tiles) {
        int max = 0;
        if (tiles != null) {
            for (TileView t : tiles) {
                if (t.elevation() > max) {
                    max = t.elevation();
                }
            }
        }
        return max;
    }

    private static double interpolatedX(EntityView curr, EntityView prev, double alpha) {
        return prev == null ? curr.worldX() : prev.worldX() + (curr.worldX() - prev.worldX()) * alpha;
    }

    private static double interpolatedY(EntityView curr, EntityView prev, double alpha) {
        return prev == null ? curr.worldY() : prev.worldY() + (curr.worldY() - prev.worldY()) * alpha;
    }

    private static double interpolatedZ(EntityView curr, EntityView prev, double alpha) {
        return prev == null ? curr.worldZ() : prev.worldZ() + (curr.worldZ() - prev.worldZ()) * alpha;
    }

    private static String summarizeEventForWorld(GameEvent event) {
        if (event == null) {
            return null;
        }
        String simpleName = event.getClass().getSimpleName();
        String lower = simpleName.toLowerCase(Locale.ROOT);
        if (lower.contains("damage") || lower.contains("attack") || lower.contains("hit")) {
            return "✦ Impacto";
        }
        if (lower.contains("death") || lower.contains("killed") || lower.contains("slain")) {
            return "☠ Abatido";
        }
        if (lower.contains("loot") || lower.contains("item") || lower.contains("pickup")) {
            return "+ Botín";
        }
        if (lower.contains("heal") || lower.contains("use") || lower.contains("consume")) {
            return "+ Suministro";
        }
        if (lower.contains("corrupt")) {
            return "☣ Corrupción";
        }
        return null;
    }

    private static Color chooseEventColor(GameEvent event) {
        String lower = event.getClass().getSimpleName().toLowerCase(Locale.ROOT);
        if (lower.contains("damage") || lower.contains("attack") || lower.contains("hit")) {
            return Color.web("#f87171");
        }
        if (lower.contains("loot") || lower.contains("item")) {
            return Color.web("#facc15");
        }
        if (lower.contains("corrupt")) {
            return Color.web("#c084fc");
        }
        return Color.web("#86efac");
    }
}
