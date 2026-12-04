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
import com.whatremain.runtime.HerebosAbilityTriggeredEvent;
import com.whatremain.runtime.HerebosEncounterTriggeredEvent;
import com.whatremain.runtime.HerebosFinalWordsEvent;
import com.whatremain.runtime.HerebosPhaseChangedEvent;
import com.whatremain.runtime.LevelRestartedEvent;
import com.whatremain.runtime.LevelTransitionedEvent;
import com.whatremain.runtime.PlayerBuriedStatusEvent;
import com.whatremain.runtime.WorldInteractionNoticeEvent;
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

    private List<TileView> cachedTileListRef;
    private String cachedLevelSignature;
    private int cachedMaxElevation;
    private List<TileView> cachedWallTiles = List.of();
    private List<TileView> cachedGoldenHazardTiles = List.of();

    private double pulseClockSeconds;
    private double goldSplashFlashTimer;
    private List<HerebosAbilityTriggeredEvent.AffectedTile> goldSplashFlashTiles = List.of();
    private double suffocationFlashTimer;
    private List<HerebosAbilityTriggeredEvent.AffectedTile> suffocationFlashTiles = List.of();

    public IsometricCanvasRenderer(VisualAssetManager assets) {
        this.assets = Objects.requireNonNull(assets, "assets");
    }

    /**
     * Purges visual asset caches and baked terrain chunks so modified PNGs in {@code ./assets/}
     * take effect on the very next rendered frame.
     */
    public void reloadVisualAssets(WorldSnapshot snapshot) {
        assets.reloadAssets();
        chunkCache.clear();
        if (snapshot != null) {
            EntityView player = findPlayer(snapshot.entities());
            double wx = player != null ? player.worldX() : snapshot.mapWidth() * 0.5;
            double wy = player != null ? player.worldY() : snapshot.mapHeight() * 0.5;
            double wz = player != null ? player.worldZ() : 0.0;
            floatingTexts.add(new FloatingCombatText(
                    "↻ Assets recargados (F5)", Color.web("#5eead4"), wx, wy, wz + 1.8, 1.5));
        }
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
            if (event instanceof HerebosAbilityTriggeredEvent hab) {
                if ("gold_splash".equals(hab.abilityId())) {
                    this.goldSplashFlashTimer = 0.65;
                    this.goldSplashFlashTiles = hab.affectedTiles();
                } else if ("golden_suffocation_impact".equals(hab.abilityId())) {
                    this.suffocationFlashTimer = 0.75;
                    this.suffocationFlashTiles = hab.affectedTiles();
                }
            }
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

        double dt = Math.max(0.0, frameDeltaSeconds);
        pulseClockSeconds += dt;
        if (goldSplashFlashTimer > 0.0) {
            goldSplashFlashTimer = Math.max(0.0, goldSplashFlashTimer - dt);
        }
        if (suffocationFlashTimer > 0.0) {
            suffocationFlashTimer = Math.max(0.0, suffocationFlashTimer - dt);
        }

        Map<Long, EntityView> prevById = indexEntities(previousSnapshot);
        EntityView currentPlayer = findPlayer(currentSnapshot.entities());
        String levelSig = (currentSnapshot.playerHud() != null
                ? currentSnapshot.playerHud().campaignLevel() + "|" + currentSnapshot.playerHud().levelTitle()
                : "") + "|" + currentSnapshot.mapWidth() + "x" + currentSnapshot.mapHeight();
        boolean levelChanged = !Objects.equals(levelSig, cachedLevelSignature);
        boolean tilesChanged = currentSnapshot.tiles() != cachedTileListRef;
        if (levelChanged) {
            prevById = Map.of();
        }

        double playerWX = currentPlayer != null
                ? interpolatedX(currentPlayer, prevById.get(currentPlayer.id()), interpolationAlpha)
                : currentSnapshot.mapWidth() * 0.5;
        double playerWY = currentPlayer != null
                ? interpolatedY(currentPlayer, prevById.get(currentPlayer.id()), interpolationAlpha)
                : currentSnapshot.mapHeight() * 0.5;
        double playerWZ = currentPlayer != null
                ? interpolatedZ(currentPlayer, prevById.get(currentPlayer.id()), interpolationAlpha)
                : 0.0;

        if (tilesChanged || levelChanged) {
            cachedTileListRef = currentSnapshot.tiles();
            cachedLevelSignature = levelSig;
            cachedMaxElevation = computeMaxElevation(cachedTileListRef);
            List<TileView> walls = new ArrayList<>();
            List<TileView> goldenHazards = new ArrayList<>();
            for (TileView t : cachedTileListRef) {
                if (t.blocksSight() || "golden_cage".equals(t.terrainId())) {
                    walls.add(t);
                }
                if (t.terrainId() != null && (t.terrainId().contains("cracked_gold")
                        || t.terrainId().contains("golden_fissure")
                        || t.terrainId().contains("suffocation_pit"))) {
                    goldenHazards.add(t);
                }
            }
            cachedWallTiles = List.copyOf(walls);
            cachedGoldenHazardTiles = List.copyOf(goldenHazards);
            if (levelChanged && currentPlayer != null) {
                camera.centerOnWorld(playerWX, playerWY, playerWZ);
            }
        } else if (currentPlayer != null) {
            camera.smoothFollowWorld(playerWX, playerWY, playerWZ, 0.16);
        }

        TileBounds visibleBounds = IsometricProjection.computeVisibleTileBounds(
                camera, currentSnapshot.mapWidth(), currentSnapshot.mapHeight(), cachedMaxElevation, 3);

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
        renderLayer2GroundDecals(gc, currentSnapshot, prevById, interpolationAlpha, visibleBounds,
                hoveredTile.orElse(null), hoveredEntity.orElse(null), camera);

        // Layer 3: Depth-Sorted Walls, Props, Drop Shadows & Dynamic Sprites + Wall Cutaway
        renderLayer3DepthSortedScene(
                gc, currentSnapshot, prevById, interpolationAlpha, visibleBounds,
                playerWX, playerWY, playerWZ, camera);

        // Layer 4: World-Space Diegetic Health Bars, Hover Nameplates & Floating Combat Text
        renderLayer4WorldOverlays(
                gc, currentSnapshot, prevById, interpolationAlpha, visibleBounds,
                hoveredEntity.orElse(null), frameDeltaSeconds, camera);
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
            TileBounds visibleBounds,
            TileView hoveredTile,
            EntityView hoveredEntity,
            Camera2D camera) {
        if (hoveredTile != null) {
            Color stroke = hoveredTile.walkable() ? Color.web("#5eead4", 0.78) : Color.web("#f87171", 0.78);
            Color fill = hoveredTile.walkable() ? Color.web("#5eead4", 0.14) : Color.web("#f87171", 0.16);
            drawTileDiamond(gc, hoveredTile.col(), hoveredTile.row(), hoveredTile.elevation(), camera, fill, stroke);
        }

        // Animated cracked gold & suffocation telegraphs on the floor tiles
        if (!cachedGoldenHazardTiles.isEmpty()) {
            double pulse = 0.55 + 0.35 * Math.sin(pulseClockSeconds * 10.0);
            for (TileView t : cachedGoldenHazardTiles) {
                if (!visibleBounds.contains(t.col(), t.row())) {
                    continue;
                }
                boolean isFissure = t.terrainId().contains("fissure") || t.terrainId().contains("suffocation");
                Color fill = isFissure
                        ? Color.web("#f59e0b", 0.24 * pulse)
                        : Color.web("#fbbf24", 0.20 * pulse);
                Color stroke = isFissure
                        ? Color.web("#fef08a", 0.90 * pulse)
                        : Color.web("#fde047", 0.85 * pulse);
                drawTileDiamond(gc, t.col(), t.row(), t.elevation(), camera, fill, stroke);
            }
        }

        // Expanding flash over Gold Splash or Sofocacion Dorada impact tiles
        if (goldSplashFlashTimer > 0.0 && !goldSplashFlashTiles.isEmpty()) {
            double intensity = Math.min(1.0, goldSplashFlashTimer / 0.65);
            Color splashFill = Color.web("#fef08a", 0.45 * intensity);
            Color splashStroke = Color.web("#facc15", 0.95 * intensity);
            for (HerebosAbilityTriggeredEvent.AffectedTile tile : goldSplashFlashTiles) {
                if (visibleBounds.contains(tile.col(), tile.row())) {
                    int elev = elevationAt(snapshot, tile.col(), tile.row());
                    drawTileDiamond(gc, tile.col(), tile.row(), elev, camera, splashFill, splashStroke);
                }
            }
        }
        if (suffocationFlashTimer > 0.0 && !suffocationFlashTiles.isEmpty()) {
            double intensity = Math.min(1.0, suffocationFlashTimer / 0.75);
            Color erupFill = Color.web("#d97706", 0.48 * intensity);
            Color erupStroke = Color.web("#fef08a", 0.95 * intensity);
            for (HerebosAbilityTriggeredEvent.AffectedTile tile : suffocationFlashTiles) {
                if (visibleBounds.contains(tile.col(), tile.row())) {
                    int elev = elevationAt(snapshot, tile.col(), tile.row());
                    drawTileDiamond(gc, tile.col(), tile.row(), elev, camera, erupFill, erupStroke);
                }
            }
        }

        double zoom = camera.getZoom();
        for (EntityView entity : snapshot.entities()) {
            if (!entity.alive() || entity.kind() == EntityKind.PROP) {
                continue;
            }
            if (!isEntityInsideBounds(entity, visibleBounds)) {
                continue;
            }
            EntityView prev = prevById.get(entity.id());
            double wx = interpolatedX(entity, prev, alpha);
            double wy = interpolatedY(entity, prev, alpha);
            double wz = interpolatedZ(entity, prev, alpha);
            ScreenPoint foot = IsometricProjection.worldToScreen(wx, wy, wz, camera);

            boolean isHovered = hoveredEntity != null && hoveredEntity.id() == entity.id();
            String arch = entity.archetypeId() == null ? "" : entity.archetypeId();
            Color ringColor = switch (entity.kind()) {
                case PLAYER -> (snapshot.playerHud() != null && snapshot.playerHud().playerBuried())
                        ? Color.web("#fde047", 0.95)
                        : Color.web("#f5b942", 0.75);
                case ENEMY -> arch.contains("herebos")
                        ? Color.web("#fbbf24", isHovered ? 1.0 : 0.92)
                        : arch.contains("archon")
                        ? Color.web("#f43f5e", isHovered ? 1.0 : 0.85)
                        : Color.web("#ef4444", isHovered ? 0.95 : 0.62);
                case NPC -> Color.web("#38bdf8", isHovered ? 0.95 : 0.62);
                case LOOT -> arch.contains("portal") || arch.contains("victory")
                        ? Color.web("#c084fc", isHovered ? 1.0 : 0.82)
                        : arch.contains("shrine")
                        ? Color.web("#2dd4bf", isHovered ? 0.98 : 0.72)
                        : arch.contains("glyph")
                        ? Color.web("#38bdf8", isHovered ? 0.98 : 0.72)
                        : Color.web("#eab308", isHovered ? 0.95 : 0.65);
                default -> Color.TRANSPARENT;
            };
            double baseRadius = arch.contains("portal") || arch.contains("victory")
                    || arch.contains("archon") || arch.contains("herebos")
                    ? 20.0
                    : 14.0;
            double rx = (isHovered ? baseRadius + 4.0 : baseRadius) * zoom;
            double ry = rx * 0.5;
            gc.setStroke(ringColor);
            gc.setLineWidth(isHovered ? 2.2 : 1.5);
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

        // Sight-blocking vertical wall columns from pre-indexed wall list within visible bounds
        long wallBaseId = 1_000_000L;
        for (TileView tile : cachedWallTiles) {
            if (!visibleBounds.contains(tile.col(), tile.row())) {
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

        // Dynamic entities & props culled against visible frustum bounds
        for (EntityView entity : snapshot.entities()) {
            if (!isEntityInsideBounds(entity, visibleBounds)) {
                continue;
            }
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
                if ("golden_cage".equals(wallTile.terrainId())) {
                    cutawayAlpha = Math.min(cutawayAlpha, 0.88);
                }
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

                boolean isBuriedPlayer = entity.kind() == EntityKind.PLAYER
                        && snapshot.playerHud() != null
                        && snapshot.playerHud().playerBuried();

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
                double spriteAnchorY = isBuriedPlayer ? foot.y() + 10.0 * zoom : foot.y();
                drawSpriteFrame(gc, frame, foot.x(), spriteAnchorY, zoom);

                if (isBuriedPlayer) {
                    drawBuriedInGoldMound(gc, foot.x(), foot.y(), zoom);
                }
            }
        }
    }

    private void renderLayer4WorldOverlays(
            GraphicsContext gc,
            WorldSnapshot snapshot,
            Map<Long, EntityView> prevById,
            double alpha,
            TileBounds visibleBounds,
            EntityView hoveredEntity,
            double frameDeltaSeconds,
            Camera2D camera) {
        double zoom = camera.getZoom();

        // World-space health bars above damaged actors or hovered target (culled by visibleBounds)
        for (EntityView entity : snapshot.entities()) {
            if (!entity.alive() || entity.maxHp() <= 0 || entity.kind() == EntityKind.LOOT || entity.kind() == EntityKind.PROP) {
                continue;
            }
            if (!isEntityInsideBounds(entity, visibleBounds)) {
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
            String arch = hoveredEntity.archetypeId() == null ? "" : hoveredEntity.archetypeId();
            String actionHint = switch (hoveredEntity.kind()) {
                case ENEMY -> " [Atacar]";
                case NPC -> " [Hablar]";
                case LOOT -> arch.contains("portal") || arch.contains("victory")
                        ? " [Cruzar]"
                        : arch.contains("shrine")
                        ? " [Consagrar]"
                        : arch.contains("glyph")
                        ? " [Recoger]"
                        : " [Saquear]";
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

    private static void drawBuriedInGoldMound(
            GraphicsContext gc, double footX, double footY, double zoom) {
        double mw = 22.0 * zoom;
        double mh = 12.0 * zoom;
        gc.setFill(Color.web("#92400e", 0.92));
        gc.fillOval(footX - mw, footY - mh, mw * 2.0, mh * 2.0);
        gc.setStroke(Color.web("#fde047", 0.95));
        gc.setLineWidth(2.0);
        gc.strokeOval(footX - mw, footY - mh, mw * 2.0, mh * 2.0);
        // Cracked molten gold fissures over the tomb
        gc.strokeLine(footX - mw * 0.65, footY - 2.0 * zoom, footX + mw * 0.45, footY + 3.0 * zoom);
        gc.strokeLine(footX + mw * 0.55, footY - 3.0 * zoom, footX - mw * 0.35, footY + 4.0 * zoom);
    }

    private static int elevationAt(WorldSnapshot snapshot, int col, int row) {
        if (snapshot == null || col < 0 || row < 0 || col >= snapshot.mapWidth() || row >= snapshot.mapHeight()) {
            return 0;
        }
        int idx = row * snapshot.mapWidth() + col;
        if (idx >= 0 && idx < snapshot.tiles().size()) {
            return snapshot.tiles().get(idx).elevation();
        }
        return 0;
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

    private static boolean isEntityInsideBounds(EntityView entity, TileBounds bounds) {
        if (bounds == null || bounds.isEmpty()) {
            return false;
        }
        int col = (int) Math.floor(entity.worldX());
        int row = (int) Math.floor(entity.worldY());
        return col >= bounds.minCol() - 2
                && col <= bounds.maxCol() + 2
                && row >= bounds.minRow() - 2
                && row <= bounds.maxRow() + 2;
    }

    private static String summarizeEventForWorld(GameEvent event) {
        if (event == null) {
            return null;
        }
        if (event instanceof HerebosFinalWordsEvent) {
            return "☠ ¡Ja, ja, ja...! ¡Lo perderás todo!";
        }
        if (event instanceof HerebosPhaseChangedEvent pc) {
            return pc.announcementEs();
        }
        if (event instanceof HerebosAbilityTriggeredEvent hab) {
            return switch (hab.abilityId()) {
                case "golden_cage_telegraph" -> "⚠ ¡Jaula de Oro!";
                case "gold_splash" -> "✦ ¡GOLD SPLASH! (-15)";
                case "golden_suffocation_telegraph" -> "⚠ ¡Casillas de Sofocación Dorada!";
                case "golden_suffocation_impact" -> "☠ ¡SOFOCACIÓN DORADA!";
                default -> null;
            };
        }
        if (event instanceof PlayerBuriedStatusEvent pbs) {
            return pbs.buried() ? "⛓ ¡ENTERRADO EN ORO!" : "✦ Libre de la sepultura dorada";
        }
        if (event instanceof HerebosEncounterTriggeredEvent) {
            return "✦ Sala de las Riquezas — Herebos Fiel";
        }
        if (event instanceof LevelRestartedEvent lr) {
            return "☠ Has caído — Reiniciando " + lr.levelTitle();
        }
        if (event instanceof LevelTransitionedEvent lt) {
            return lt.campaignCompleted() ? "★ ¡VICTORIA!" : "⟁ " + lt.levelTitle();
        }
        if (event instanceof WorldInteractionNoticeEvent notice) {
            return notice.messageEs();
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
        if (event instanceof HerebosAbilityTriggeredEvent
                || event instanceof HerebosPhaseChangedEvent
                || event instanceof PlayerBuriedStatusEvent) {
            return Color.web("#fde047");
        }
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
