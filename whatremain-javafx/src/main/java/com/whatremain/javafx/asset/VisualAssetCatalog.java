package com.whatremain.javafx.asset;

import com.whatremain.javafx.iso.IsometricProjection;
import com.whatremain.kernel.event.GameEvent;
import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.FacingDirection;
import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Multi-tier visual asset catalog resolving domain IDs in strict priority order:
 * <ol>
 *   <li>External editable {@code ./assets/{tiles,walls,entities,icons}/*.png} files on disk</li>
 *   <li>Packaged classpath resources under {@code /assets/...}</li>
 *   <li>Deterministic dark-fantasy procedural isometric synthesis in memory</li>
 * </ol>
 *
 * <p>Supports live hot-reload via {@link #reloadAssets()} (bound to {@code F5}).
 */
public final class VisualAssetCatalog implements VisualAssetManager {

    private static final int TILE_W = (int) IsometricProjection.TILE_WIDTH;       // 64
    private static final int TILE_H = (int) IsometricProjection.TILE_HEIGHT;      // 32
    private static final int HALF_W = TILE_W / 2;                                 // 32
    private static final int HALF_H = TILE_H / 2;                                 // 16
    private static final int ELEV_PX = (int) IsometricProjection.ELEVATION_STEP;  // 16
    private static final int WALL_HEIGHT_PX = 44;

    private final AssetPathResolver pathResolver;
    private final Map<String, Image> rawImageCache = new HashMap<>();
    private final Map<String, SpriteFrame> tileCache = new HashMap<>();
    private final Map<String, SpriteFrame> wallCache = new HashMap<>();
    private final Map<String, SpriteFrame> entityCache = new HashMap<>();
    private final Map<String, Image> itemIconCache = new HashMap<>();
    private final Map<String, Image> portraitCache = new HashMap<>();

    private long processedEventCount;
    private long reloadGeneration;

    public VisualAssetCatalog() {
        this(new AssetPathResolver());
    }

    public VisualAssetCatalog(Path customExternalAssetsDir) {
        this(new AssetPathResolver(
                List.of(Objects.requireNonNull(customExternalAssetsDir, "customExternalAssetsDir")),
                path -> VisualAssetCatalog.class.getResource(path)));
    }

    public VisualAssetCatalog(AssetPathResolver pathResolver) {
        this.pathResolver = Objects.requireNonNull(pathResolver, "pathResolver");
    }

    public AssetPathResolver getPathResolver() {
        return pathResolver;
    }

    @Override
    public void reloadAssets() {
        rawImageCache.clear();
        tileCache.clear();
        wallCache.clear();
        entityCache.clear();
        itemIconCache.clear();
        portraitCache.clear();
        reloadGeneration++;
    }

    public long getReloadGeneration() {
        return reloadGeneration;
    }

    @Override
    public SpriteFrame resolveTerrainTile(String terrainId, int elevation, boolean blocksSight) {
        int clampedElev = Math.max(0, Math.min(8, elevation));
        String normId = normalizeId(terrainId, "scorched_earth");
        String key = normId + "|e=" + clampedElev + "|b=" + blocksSight;
        return tileCache.computeIfAbsent(key, k -> loadOrBuildTerrainTile(normId, clampedElev, blocksSight));
    }

    @Override
    public SpriteFrame resolveWallBlock(String terrainId, int elevation) {
        int clampedElev = Math.max(0, Math.min(8, elevation));
        String normId = normalizeId(terrainId, "ruined_wall");
        String key = "wall|" + normId + "|e=" + clampedElev;
        return wallCache.computeIfAbsent(key, k -> loadOrBuildWallBlock(normId, clampedElev));
    }

    @Override
    public SpriteFrame resolveEntitySprite(
            String archetypeId,
            EntityKind kind,
            FacingDirection facing,
            ActionState actionState,
            long animationTick) {
        EntityKind safeKind = kind != null ? kind : EntityKind.PROP;
        FacingDirection safeFacing = facing != null ? facing : FacingDirection.S;
        ActionState safeState = actionState != null ? actionState : ActionState.IDLE;
        int animPhase = (safeState == ActionState.MOVING || safeState == ActionState.ATTACKING)
                ? (int) ((Math.max(0L, animationTick) / 8L) % 2L)
                : 0;
        String normId = normalizeId(archetypeId, safeKind.name().toLowerCase(Locale.ROOT));
        String key = normId + "|" + safeKind + "|" + safeFacing + "|" + safeState + "|" + animPhase;
        return entityCache.computeIfAbsent(
                key, k -> loadOrBuildEntitySprite(normId, safeKind, safeFacing, safeState, animPhase));
    }

    @Override
    public Image resolveItemIcon(String itemId) {
        String normId = normalizeId(itemId, "salvage");
        return itemIconCache.computeIfAbsent(normId, this::loadOrBuildItemIcon);
    }

    @Override
    public Image resolveClassPortrait(String archetypeId) {
        String normId = normalizeId(archetypeId, "survivor_wanderer");
        return portraitCache.computeIfAbsent(normId, this::loadOrBuildPortrait);
    }

    @Override
    public void onGameEvent(GameEvent event) {
        if (event != null) {
            processedEventCount++;
        }
    }

    public long getProcessedEventCount() {
        return processedEventCount;
    }

    private SpriteFrame loadOrBuildTerrainTile(String terrainId, int elevation, boolean blocksSight) {
        ResolvedAssetSource source = pathResolver.resolveTerrainSource(terrainId, elevation);
        Image loaded = loadRawImage(source);
        if (loaded != null) {
            double w = loaded.getWidth();
            double h = loaded.getHeight();
            double topDiamondHalfH = (w / IsometricProjection.TILE_WIDTH) * IsometricProjection.HALF_TILE_HEIGHT;
            return new SpriteFrame(loaded, 0, 0, w, h, w * 0.5, Math.min(h * 0.5, topDiamondHalfH));
        }
        return buildProceduralTerrainTile(terrainId, elevation, blocksSight);
    }

    private SpriteFrame loadOrBuildWallBlock(String terrainId, int elevation) {
        ResolvedAssetSource source = pathResolver.resolveWallSource(terrainId, elevation);
        Image loaded = loadRawImage(source);
        if (loaded != null) {
            double w = loaded.getWidth();
            double h = loaded.getHeight();
            double baseDiamondHalfH = (w / IsometricProjection.TILE_WIDTH) * IsometricProjection.HALF_TILE_HEIGHT;
            double pivotY = Math.max(h * 0.5, h - baseDiamondHalfH);
            return new SpriteFrame(loaded, 0, 0, w, h, w * 0.5, pivotY);
        }
        return buildProceduralWallColumn(terrainId);
    }

    private SpriteFrame loadOrBuildEntitySprite(
            String archetypeId,
            EntityKind kind,
            FacingDirection facing,
            ActionState state,
            int animPhase) {
        ResolvedAssetSource source = pathResolver.resolveEntitySource(archetypeId, facing, state, animPhase);
        Image loaded = loadRawImage(source);
        if (loaded != null) {
            int imgW = (int) Math.round(loaded.getWidth());
            int imgH = (int) Math.round(loaded.getHeight());
            if (source.spriteSheet()) {
                SpriteSheetLayout.CellRegion cell = SpriteSheetLayout.computeCell(
                        imgW, imgH, facing, state, animPhase);
                return new SpriteFrame(
                        loaded,
                        cell.srcX(),
                        cell.srcY(),
                        cell.srcW(),
                        cell.srcH(),
                        cell.pivotX(),
                        cell.pivotY());
            }
            double footInset = Math.max(2.0, Math.round(imgH * (6.0 / 64.0)));
            double pivotY = Math.max(imgH * 0.5, imgH - footInset);
            return new SpriteFrame(loaded, 0, 0, imgW, imgH, imgW * 0.5, pivotY);
        }
        return buildProceduralEntitySprite(archetypeId, kind, facing, state, animPhase);
    }

    private Image loadOrBuildItemIcon(String itemId) {
        ResolvedAssetSource source = pathResolver.resolveItemIconSource(itemId);
        Image loaded = loadRawImage(source);
        if (loaded != null) {
            return loaded;
        }
        return buildProceduralItemIcon(itemId);
    }

    private Image loadOrBuildPortrait(String archetypeId) {
        ResolvedAssetSource source = pathResolver.resolvePortraitSource(archetypeId);
        Image loaded = loadRawImage(source);
        if (loaded != null) {
            return loaded;
        }
        return buildProceduralPortrait(archetypeId);
    }

    private Image loadRawImage(ResolvedAssetSource source) {
        if (source == null || source.kind() == ResolvedAssetSource.SourceKind.PROCEDURAL_FALLBACK) {
            return null;
        }
        String cacheKey = source.kind() + ":" + (source.externalFile() != null
                ? source.externalFile().toString()
                : source.classpathResource());
        if (rawImageCache.containsKey(cacheKey)) {
            return rawImageCache.get(cacheKey);
        }

        Image image = null;
        if (source.kind() == ResolvedAssetSource.SourceKind.EXTERNAL_FILE && source.externalFile() != null) {
            try (InputStream in = Files.newInputStream(source.externalFile())) {
                Image candidate = new Image(in);
                if (!candidate.isError() && candidate.getWidth() >= 1.0 && candidate.getHeight() >= 1.0) {
                    image = candidate;
                }
            } catch (IOException ignored) {
                // Gracefully fall back to procedural texture if file is mid-write or unreadable
            }
        } else if (source.kind() == ResolvedAssetSource.SourceKind.CLASSPATH_RESOURCE
                && source.classpathResource() != null) {
            try (InputStream in = VisualAssetCatalog.class.getResourceAsStream(source.classpathResource())) {
                if (in != null) {
                    Image candidate = new Image(in);
                    if (!candidate.isError() && candidate.getWidth() >= 1.0 && candidate.getHeight() >= 1.0) {
                        image = candidate;
                    }
                }
            } catch (IOException ignored) {
                // Fall back cleanly
            }
        }

        if (image != null) {
            rawImageCache.put(cacheKey, image);
        }
        return image;
    }

    private SpriteFrame buildProceduralTerrainTile(String terrainId, int elevation, boolean blocksSight) {
        int skirtHeight = elevation * ELEV_PX + 4;
        int imgH = TILE_H + skirtHeight;
        WritableImage image = new WritableImage(TILE_W, imgH);
        PixelWriter pw = image.getPixelWriter();

        Color baseColor = chooseTerrainBaseColor(terrainId, blocksSight);
        Color bevelColor = baseColor.brighter().interpolate(Color.web("#b8aa96"), 0.18);
        Color leftCliff = baseColor.darker();
        Color rightCliff = baseColor.darker().darker();
        int seed = terrainId.hashCode();

        // 1. Top isometric diamond [0..TILE_W, 0..TILE_H]
        for (int y = 0; y < TILE_H; y++) {
            for (int x = 0; x < TILE_W; x++) {
                double dx = Math.abs((x + 0.5) - HALF_W);
                double dy = Math.abs((y + 0.5) - HALF_H);
                double manhattan = dx / HALF_W + dy / HALF_H;
                if (manhattan <= 1.0) {
                    boolean border = manhattan >= 0.90;
                    double grain = pseudoNoise(x, y, seed) * 0.10 - 0.05;
                    Color pixel = border ? bevelColor : adjustBrightness(baseColor, grain);
                    if (!border && terrainId.contains("blight") && pseudoNoise(x * 2, y * 2, seed + 17) > 0.86) {
                        pixel = Color.web("#6f3b8e");
                    } else if (!border && terrainId.contains("chasm") && pseudoNoise(x * 2, y * 2, seed + 31) > 0.84) {
                        pixel = Color.web("#4dbd5f");
                    } else if (!border && terrainId.contains("ramp") && (x + y) % 7 == 0) {
                        pixel = baseColor.brighter();
                    } else if (isGoldenCrackedTerrain(terrainId)) {
                        boolean jaggedCrack = Math.abs((x - HALF_W) - (y - HALF_H) * 1.6) <= 1.2
                                || Math.abs((x - HALF_W) + (y - HALF_H) * 1.4) <= 1.2
                                || pseudoNoise(x * 2, y * 2, seed + 41) > 0.80;
                        if (border || jaggedCrack) {
                            pixel = terrainId.contains("fissure")
                                    ? Color.web("#fef08a")
                                    : Color.web("#fde047");
                        }
                    }
                    pw.setColor(x, y, pixel);
                }
            }
        }

        // 2. Shaded left and right vertical cliff skirts below the lower V of the diamond
        for (int x = 0; x < TILE_W; x++) {
            double dx = Math.abs((x + 0.5) - HALF_W);
            int lowerDiamondY = (int) Math.round(HALF_H + (1.0 - dx / HALF_W) * HALF_H);
            boolean isLeftFace = x < HALF_W;
            Color faceBase = isLeftFace ? leftCliff : rightCliff;
            for (int sy = 0; sy < skirtHeight; sy++) {
                int py = lowerDiamondY + sy;
                if (py >= 0 && py < imgH) {
                    boolean strataLine = (sy > 0 && sy % ELEV_PX == 0);
                    double shade = strataLine ? -0.14 : (pseudoNoise(x, sy, seed + 99) * 0.06 - 0.03);
                    pw.setColor(x, py, adjustBrightness(faceBase, shade));
                }
            }
        }

        return new SpriteFrame(image, 0, 0, TILE_W, imgH, HALF_W, HALF_H);
    }

    private SpriteFrame buildProceduralWallColumn(String terrainId) {
        if ("golden_cage".equals(terrainId)) {
            int imgH = TILE_H + WALL_HEIGHT_PX;
            WritableImage image = new WritableImage(TILE_W, imgH);
            PixelWriter pw = image.getPixelWriter();
            Color goldBar = Color.web("#fbbf24");
            Color goldHighlight = Color.web("#fef08a");
            Color darkGold = Color.web("#b45309");

            // Glowing base diamond outline
            for (int y = 0; y < TILE_H; y++) {
                for (int x = 0; x < TILE_W; x++) {
                    double dx = Math.abs((x + 0.5) - HALF_W);
                    double dy = Math.abs((y + 0.5) - HALF_H);
                    double m = dx / HALF_W + dy / HALF_H;
                    if (m <= 1.0 && m >= 0.78) {
                        pw.setColor(x, y + WALL_HEIGHT_PX, goldBar);
                    }
                }
            }
            // Tall golden cage bars around tile perimeter
            int[] barXs = {HALF_W - 22, HALF_W - 10, HALF_W, HALF_W + 10, HALF_W + 20};
            for (int bx : barXs) {
                fillRect(pw, TILE_W, imgH, bx - 1, 6, 3, WALL_HEIGHT_PX + HALF_H - 4, darkGold);
                fillRect(pw, TILE_W, imgH, bx, 6, 1, WALL_HEIGHT_PX + HALF_H - 4, goldHighlight);
            }
            // Horizontal gilded cage crossbars
            fillRect(pw, TILE_W, imgH, 8, 8, TILE_W - 16, 4, goldHighlight);
            fillRect(pw, TILE_W, imgH, 8, 22, TILE_W - 16, 3, goldBar);
            return new SpriteFrame(image, 0, 0, TILE_W, imgH, HALF_W, HALF_H + WALL_HEIGHT_PX);
        }

        int imgH = TILE_H + WALL_HEIGHT_PX;
        WritableImage image = new WritableImage(TILE_W, imgH);
        PixelWriter pw = image.getPixelWriter();

        Color roofColor = Color.web("#4b4642");
        Color leftWall = Color.web("#3b3633");
        Color rightWall = Color.web("#292523");
        Color rimColor = Color.web("#6b635b");
        int seed = terrainId.hashCode() ^ 0x55AA;

        for (int y = 0; y < TILE_H; y++) {
            for (int x = 0; x < TILE_W; x++) {
                double dx = Math.abs((x + 0.5) - HALF_W);
                double dy = Math.abs((y + 0.5) - HALF_H);
                double m = dx / HALF_W + dy / HALF_H;
                if (m <= 1.0) {
                    Color c = m > 0.88 ? rimColor : adjustBrightness(roofColor, pseudoNoise(x, y, seed) * 0.08 - 0.04);
                    pw.setColor(x, y, c);
                }
            }
        }

        for (int x = 0; x < TILE_W; x++) {
            double dx = Math.abs((x + 0.5) - HALF_W);
            int roofBottomY = (int) Math.round(HALF_H + (1.0 - dx / HALF_W) * HALF_H);
            Color face = x < HALF_W ? leftWall : rightWall;
            for (int wy = 0; wy < WALL_HEIGHT_PX; wy++) {
                int py = roofBottomY + wy;
                if (py >= 0 && py < imgH) {
                    boolean mortar = (wy % 11 == 0) || ((x + (wy / 11) * 7) % 14 == 0);
                    Color c = mortar ? face.darker() : adjustBrightness(face, pseudoNoise(x, wy, seed) * 0.08 - 0.04);
                    pw.setColor(x, py, c);
                }
            }
        }

        return new SpriteFrame(image, 0, 0, TILE_W, imgH, HALF_W, HALF_H + WALL_HEIGHT_PX);
    }

    private SpriteFrame buildProceduralEntitySprite(
            String archetypeId,
            EntityKind kind,
            FacingDirection facing,
            ActionState state,
            int animPhase) {
        int w = 48;
        int h = 64;
        WritableImage image = new WritableImage(w, h);
        PixelWriter pw = image.getPixelWriter();

        if (state == ActionState.DEAD) {
            drawCollapsedSilhouette(pw, w, h, kind);
            return new SpriteFrame(image, 0, 0, w, h, w * 0.5, h - 8.0);
        }

        if (kind == EntityKind.LOOT) {
            if (archetypeId.contains("portal") || archetypeId.contains("victory")) {
                drawRunicPortal(pw, w, h, archetypeId.contains("victory") || archetypeId.contains("herebos_exit"));
            } else if (archetypeId.contains("shrine")) {
                drawPowerShrine(pw, w, h, archetypeId);
            } else if (archetypeId.contains("glyph")) {
                drawCollectibleGlyph(pw, w, h);
            } else if (archetypeId.contains("treasury")) {
                drawRoyalTreasuryChest(pw, w, h);
            } else {
                drawSupplyCrate(pw, w, h, archetypeId.contains("reliquary"));
            }
            return new SpriteFrame(image, 0, 0, w, h, w * 0.5, h - 6.0);
        }

        if (kind == EntityKind.PROP) {
            if (archetypeId.contains("brazier")) {
                drawRunicBrazier(pw, w, h);
            } else if (archetypeId.contains("treasure")) {
                drawTreasurePile(pw, w, h);
            } else {
                drawRuinedObelisk(pw, w, h, archetypeId.hashCode());
            }
            return new SpriteFrame(image, 0, 0, w, h, w * 0.5, h - 6.0);
        }

        Color cloakColor = switch (kind) {
            case PLAYER -> archetypeId.contains("mage")
                    ? Color.web("#3b265e")
                    : archetypeId.contains("paladin")
                    ? Color.web("#787e8a")
                    : archetypeId.contains("rogue")
                    ? Color.web("#27302d")
                    : Color.web("#3a5a6b");
            case ENEMY -> archetypeId.contains("herebos")
                    ? Color.web("#7f1d1d")
                    : archetypeId.contains("archon")
                    ? Color.web("#581c87")
                    : archetypeId.contains("warden")
                    ? Color.web("#475569")
                    : archetypeId.contains("marksman")
                    ? Color.web("#78350f")
                    : archetypeId.contains("raider")
                    ? Color.web("#6e2c26")
                    : archetypeId.contains("stalker")
                    ? Color.web("#4c2f63")
                    : Color.web("#4d5938");
            case NPC -> archetypeId.contains("sister_mage")
                    ? Color.web("#5b3a82")
                    : archetypeId.contains("sister_paladin")
                    ? Color.web("#9ca3af")
                    : archetypeId.contains("sister_rogue")
                    ? Color.web("#2b453e")
                    : Color.web("#6c5837");
            default -> Color.web("#555555");
        };
        Color accentColor = switch (kind) {
            case PLAYER -> archetypeId.contains("mage")
                    ? Color.web("#c084fc")
                    : archetypeId.contains("paladin")
                    ? Color.web("#fbbf24")
                    : archetypeId.contains("rogue")
                    ? Color.web("#34d399")
                    : Color.web("#f2b652");
            case ENEMY -> archetypeId.contains("herebos")
                    ? Color.web("#fbbf24")
                    : archetypeId.contains("archon")
                    ? Color.web("#f43f5e")
                    : archetypeId.contains("warden")
                    ? Color.web("#facc15")
                    : archetypeId.contains("marksman")
                    ? Color.web("#fb923c")
                    : archetypeId.contains("stalker")
                    ? Color.web("#c084fc")
                    : Color.web("#e04848");
            case NPC -> archetypeId.contains("sister_mage")
                    ? Color.web("#e879f9")
                    : archetypeId.contains("sister_paladin")
                    ? Color.web("#fde047")
                    : archetypeId.contains("sister_rogue")
                    ? Color.web("#5eead4")
                    : Color.web("#67c7b8");
            default -> Color.web("#aaaaaa");
        };
        Color skinOrHood = kind == EntityKind.ENEMY ? Color.web("#8a9478") : Color.web("#d4b499");

        int bobY = (state == ActionState.MOVING && animPhase == 1) ? -2 : 0;
        int lungeX = (state == ActionState.ATTACKING && animPhase == 1) ? facingOffsetX(facing) * 3 : 0;
        int cx = w / 2 + lungeX;
        int footY = h - 6;

        int stride = (state == ActionState.MOVING) ? (animPhase == 0 ? -2 : 2) : 0;
        fillRect(pw, w, h, cx - 6, footY - 12 + stride, 4, 12, Color.web("#231f1e"));
        fillRect(pw, w, h, cx + 2, footY - 12 - stride, 4, 12, Color.web("#231f1e"));

        fillTrapezoid(pw, w, h, cx, footY - 34 + bobY, 12, 18, 23, cloakColor);
        fillRect(pw, w, h, cx - 8, footY - 35 + bobY, 16, 5, cloakColor.brighter());

        fillCircle(pw, w, h, cx, footY - 42 + bobY, 6, skinOrHood);
        fillCircle(pw, w, h, cx, footY - 44 + bobY, 6, cloakColor.darker());

        int dirX = facingOffsetX(facing);
        int dirY = facingOffsetY(facing);
        if (dirY >= 0) {
            fillRect(pw, w, h, cx + dirX * 2 - 3, footY - 42 + bobY, 2, 2, accentColor);
            fillRect(pw, w, h, cx + dirX * 2 + 1, footY - 42 + bobY, 2, 2, accentColor);
        }
        int handX = cx + (dirX != 0 ? dirX * 9 : 8);
        int handY = footY - 26 + bobY + dirY * 2;
        if (kind == EntityKind.PLAYER) {
            if (archetypeId.contains("mage")) {
                // Arcane ash staff + glowing violet-amber rune orb
                fillRect(pw, w, h, handX - 1, footY - 46 + bobY, 2, 40, Color.web("#6d4c3d"));
                fillCircle(pw, w, h, handX, footY - 48 + bobY, 4, Color.web("#c084fc"));
                fillCircle(pw, w, h, handX, footY - 48 + bobY, 2, Color.web("#fde68a"));
            } else if (archetypeId.contains("paladin")) {
                // Consecrated broadsword + gilded tower shield on off-hand
                fillRect(pw, w, h, handX - 2, handY - 13, 3, 16, Color.web("#e2e8f0"));
                fillRect(pw, w, h, handX - 4, handY - 1, 7, 2, Color.web("#fbbf24"));
                int shieldX = cx - (dirX != 0 ? dirX * 9 : 8);
                fillRect(pw, w, h, shieldX - 4, handY - 6, 8, 12, Color.web("#94a3b8"));
                fillRect(pw, w, h, shieldX - 1, handY - 4, 2, 8, Color.web("#fbbf24"));
            } else if (archetypeId.contains("rogue")) {
                // Twin curved shadow daggers with emerald edge glint
                int offX = cx - (dirX != 0 ? dirX * 8 : 7);
                fillRect(pw, w, h, handX - 1, handY - 7, 2, 10, Color.web("#cbd5e1"));
                fillRect(pw, w, h, offX - 1, handY - 5, 2, 9, Color.web("#34d399"));
            } else {
                fillRect(pw, w, h, handX - 2, handY - 8, 3, 12, Color.web("#cfd6de"));
                fillCircle(pw, w, h, cx - (dirX != 0 ? dirX * 8 : 7), handY + 2, 3, accentColor);
            }
        } else if (kind == EntityKind.ENEMY) {
            if (archetypeId.contains("herebos")) {
                // Golden horned crown & gilded halberd for dungeon boss Herebos Fiel
                fillRect(pw, w, h, cx - 7, footY - 51 + bobY, 3, 6, accentColor);
                fillRect(pw, w, h, cx + 4, footY - 51 + bobY, 3, 6, accentColor);
                fillRect(pw, w, h, cx - 5, footY - 47 + bobY, 10, 2, Color.web("#fef08a"));
                fillRect(pw, w, h, handX - 1, footY - 46 + bobY, 2, 42, Color.web("#b45309"));
                fillCircle(pw, w, h, handX, footY - 46 + bobY, 4, accentColor);
            } else {
                fillRect(pw, w, h, handX - 2, handY - 10, 3, 13, accentColor);
            }
        } else if (archetypeId.contains("sister_")) {
            // Class-adapted lantern / talisman carried by sister Lyra
            fillCircle(pw, w, h, handX, handY - 2, 4, accentColor);
            fillCircle(pw, w, h, handX, handY - 2, 2, Color.WHITE);
        } else {
            fillRect(pw, w, h, handX - 1, footY - 44 + bobY, 2, 38, Color.web("#8d6e48"));
            fillCircle(pw, w, h, handX, footY - 45 + bobY, 3, accentColor);
        }

        return new SpriteFrame(image, 0, 0, w, h, w * 0.5, footY);
    }

    private Image buildProceduralItemIcon(String itemId) {
        int size = 28;
        WritableImage icon = new WritableImage(size, size);
        PixelWriter pw = icon.getPixelWriter();
        Color primary;
        if (itemId.contains("staff") || itemId.contains("orb") || itemId.contains("focus")) {
            primary = Color.web("#a855f7");
        } else if (itemId.contains("grimoire") || itemId.contains("scroll") || itemId.contains("ward")) {
            primary = Color.web("#7c3aed");
        } else if (itemId.contains("ether") || itemId.contains("phial")) {
            primary = Color.web("#38bdf8");
        } else if (itemId.contains("robe")) {
            primary = Color.web("#4c2a85");
        } else if (itemId.contains("mace") || itemId.contains("halberd") || itemId.contains("seal")) {
            primary = Color.web("#eab308");
        } else if (itemId.contains("shield") || itemId.contains("plate")) {
            primary = Color.web("#94a3b8");
        } else if (itemId.contains("daggers") || itemId.contains("dirk") || itemId.contains("nightfang")) {
            primary = Color.web("#10b981");
        } else if (itemId.contains("cloak") || itemId.contains("smoke")) {
            primary = Color.web("#0f766e");
        } else if (itemId.contains("salve") || itemId.contains("med") || itemId.contains("stim")) {
            primary = Color.web("#c94a4a");
        } else if (itemId.contains("ration")) {
            primary = Color.web("#b88644");
        } else if (itemId.contains("blade")) {
            primary = Color.web("#90b4ce");
        } else if (itemId.contains("coat")) {
            primary = Color.web("#4d6b7a");
        } else if (itemId.contains("shard") || itemId.contains("relic")) {
            primary = Color.web("#9d5ce6");
        } else {
            primary = Color.web("#c9973e");
        }
        fillCircle(pw, size, size, size / 2, size / 2, 9, primary);
        fillCircle(pw, size, size, size / 2 - 2, size / 2 - 2, 3, primary.brighter());
        return icon;
    }

    private Image buildProceduralPortrait(String archetypeId) {
        int w = 120;
        int h = 140;
        WritableImage portrait = new WritableImage(w, h);
        PixelWriter pw = portrait.getPixelWriter();

        boolean isMage = archetypeId.contains("mage");
        boolean isPaladin = archetypeId.contains("paladin");
        boolean isRogue = archetypeId.contains("rogue");

        Color bgTop = isMage
                ? Color.web("#1c1230")
                : isPaladin ? Color.web("#2b2316") : isRogue ? Color.web("#11211d") : Color.web("#1b1d24");
        Color bgBottom = Color.web("#0b0c10");
        Color cloak = isMage
                ? Color.web("#4c2a85")
                : isPaladin ? Color.web("#8b95a5") : isRogue ? Color.web("#263532") : Color.web("#3a5a6b");
        Color accent = isMage
                ? Color.web("#c084fc")
                : isPaladin ? Color.web("#fbbf24") : isRogue ? Color.web("#34d399") : Color.web("#f2b652");

        // Atmospheric backdrop + ornate inner frame
        for (int y = 0; y < h; y++) {
            double t = (double) y / (h - 1);
            Color rowColor = bgTop.interpolate(bgBottom, t);
            for (int x = 0; x < w; x++) {
                boolean border = x < 2 || x >= w - 2 || y < 2 || y >= h - 2;
                pw.setColor(x, y, border ? accent.darker() : rowColor);
            }
        }

        // Halo / emblem behind head
        fillCircle(pw, w, h, w / 2, 50, 32, accent.deriveColor(0, 1.0, 0.55, 0.35));
        fillCircle(pw, w, h, w / 2, 50, 24, bgTop.brighter());

        // Shoulders & armor silhouette
        fillTrapezoid(pw, w, h, w / 2, 82, 46, 88, 56, cloak);
        if (isPaladin) {
            // Golden tabard & pauldrons
            fillRect(pw, w, h, w / 2 - 10, 84, 20, 52, Color.web("#b45309"));
            fillRect(pw, w, h, w / 2 - 3, 88, 6, 40, accent);
        } else if (isMage) {
            // Arcane rune stole & glowing staff crystal
            fillRect(pw, w, h, w / 2 - 14, 84, 5, 50, accent.darker());
            fillRect(pw, w, h, w / 2 + 9, 84, 5, 50, accent.darker());
            fillRect(pw, w, h, 92, 28, 4, 108, Color.web("#6d4c3d"));
            fillCircle(pw, w, h, 94, 26, 9, accent);
            fillCircle(pw, w, h, 94, 26, 4, Color.web("#fef08a"));
        } else if (isRogue) {
            // Crossed bandolier + twin daggers glint
            fillRect(pw, w, h, 24, 92, 4, 42, Color.web("#cbd5e1"));
            fillRect(pw, w, h, 92, 92, 4, 42, accent);
        }

        // Hood / helm & visage
        fillCircle(pw, w, h, w / 2, 52, 21, cloak.darker());
        if (isPaladin) {
            // Greathelm faceplate + T-visor
            fillRect(pw, w, h, w / 2 - 14, 38, 28, 30, Color.web("#cbd5e1"));
            fillRect(pw, w, h, w / 2 - 10, 48, 20, 4, Color.web("#1e293b"));
            fillRect(pw, w, h, w / 2 - 2, 48, 4, 16, Color.web("#1e293b"));
            fillRect(pw, w, h, w / 2 - 7, 49, 4, 2, accent);
            fillRect(pw, w, h, w / 2 + 3, 49, 4, 2, accent);
        } else {
            // Shadowed face under cowl + glowing ARPG eyes
            fillCircle(pw, w, h, w / 2, 55, 14, isRogue ? Color.web("#1f2421") : Color.web("#c8a68a"));
            if (isRogue) {
                // Lower mask wrap
                fillRect(pw, w, h, w / 2 - 13, 56, 26, 13, Color.web("#312e2b"));
            }
            fillRect(pw, w, h, w / 2 - 7, 50, 4, 3, accent);
            fillRect(pw, w, h, w / 2 + 3, 50, 4, 3, accent);
        }

        return portrait;
    }

    private static void drawRoyalTreasuryChest(PixelWriter pw, int w, int h) {
        int cx = w / 2;
        int base = h - 6;
        fillTrapezoid(pw, w, h, cx, base - 20, 24, 24, 18, Color.web("#78350f"));
        fillRect(pw, w, h, cx - 12, base - 21, 24, 5, Color.web("#fbbf24"));
        fillRect(pw, w, h, cx - 3, base - 15, 6, 5, Color.web("#fde047"));
        fillCircle(pw, w, h, cx, base - 12, 2, Color.web("#f43f5e"));
    }

    private static void drawTreasurePile(PixelWriter pw, int w, int h) {
        int cx = w / 2;
        int base = h - 6;
        fillTrapezoid(pw, w, h, cx, base - 14, 14, 30, 12, Color.web("#d97706"));
        fillTrapezoid(pw, w, h, cx, base - 17, 10, 22, 8, Color.web("#fbbf24"));
        fillCircle(pw, w, h, cx - 5, base - 12, 3, Color.web("#fde047"));
        fillCircle(pw, w, h, cx + 5, base - 10, 3, Color.web("#38bdf8"));
        fillCircle(pw, w, h, cx + 1, base - 16, 2, Color.web("#f43f5e"));
    }

    private static void drawSupplyCrate(PixelWriter pw, int w, int h, boolean reliquary) {
        int cx = w / 2;
        int base = h - 6;
        Color body = reliquary ? Color.web("#474d5c") : Color.web("#6b4f31");
        Color lid = reliquary ? Color.web("#647087") : Color.web("#8c6943");
        Color clasp = reliquary ? Color.web("#5eead4") : Color.web("#e8b04b");
        fillTrapezoid(pw, w, h, cx, base - 18, 22, 22, 16, body);
        fillRect(pw, w, h, cx - 11, base - 19, 22, 4, lid);
        fillRect(pw, w, h, cx - 3, base - 14, 6, 5, clasp);
    }

    private static void drawRunicPortal(PixelWriter pw, int w, int h, boolean victoryAltar) {
        int cx = w / 2;
        int base = h - 6;
        Color archStone = Color.web("#3b3545");
        Color coreGlow = victoryAltar ? Color.web("#facc15") : Color.web("#a855f7");
        Color innerGlow = victoryAltar ? Color.web("#fef08a") : Color.web("#e9d5ff");
        fillRect(pw, w, h, cx - 15, base - 44, 6, 42, archStone);
        fillRect(pw, w, h, cx + 9, base - 44, 6, 42, archStone);
        fillRect(pw, w, h, cx - 16, base - 48, 32, 6, archStone.brighter());
        fillCircle(pw, w, h, cx, base - 23, 10, coreGlow);
        fillCircle(pw, w, h, cx, base - 23, 5, innerGlow);
    }

    private static void drawPowerShrine(PixelWriter pw, int w, int h, String archetypeId) {
        int cx = w / 2;
        int base = h - 6;
        Color gem = archetypeId.contains("might")
                ? Color.web("#f97316")
                : archetypeId.contains("purity")
                ? Color.web("#2dd4bf")
                : Color.web("#ef4444");
        fillTrapezoid(pw, w, h, cx, base - 26, 10, 20, 24, Color.web("#4b5563"));
        fillCircle(pw, w, h, cx, base - 33, 6, gem);
        fillCircle(pw, w, h, cx - 1, base - 34, 2, Color.WHITE);
    }

    private static void drawCollectibleGlyph(PixelWriter pw, int w, int h) {
        int cx = w / 2;
        int base = h - 6;
        fillTrapezoid(pw, w, h, cx, base - 10, 14, 18, 8, Color.web("#334155"));
        fillCircle(pw, w, h, cx, base - 22, 7, Color.web("#38bdf8"));
        fillCircle(pw, w, h, cx, base - 22, 3, Color.web("#fde047"));
    }

    private static void drawRunicBrazier(PixelWriter pw, int w, int h) {
        int cx = w / 2;
        int base = h - 6;
        fillTrapezoid(pw, w, h, cx, base - 20, 16, 10, 18, Color.web("#3f3a36"));
        fillCircle(pw, w, h, cx, base - 23, 6, Color.web("#ea580c"));
        fillCircle(pw, w, h, cx, base - 25, 3, Color.web("#fde047"));
    }

    private static void drawRuinedObelisk(PixelWriter pw, int w, int h, int seed) {
        int cx = w / 2;
        int base = h - 6;
        Color stone = Color.web("#54504c");
        fillTrapezoid(pw, w, h, cx, base - 42, 10, 18, 40, adjustBrightness(stone, (seed & 7) * 0.01));
    }

    private static void drawCollapsedSilhouette(PixelWriter pw, int w, int h, EntityKind kind) {
        Color corpseColor = kind == EntityKind.ENEMY ? Color.web("#3c332e") : Color.web("#443d38");
        fillTrapezoid(pw, w, h, w / 2, h - 14, 24, 28, 7, corpseColor);
    }

    private static boolean isGoldenCrackedTerrain(String terrainId) {
        return terrainId.contains("cracked_gold")
                || terrainId.contains("golden_fissure")
                || terrainId.contains("suffocation_pit");
    }

    private static Color chooseTerrainBaseColor(String terrainId, boolean blocksSight) {
        if (terrainId.contains("golden_suffocation_pit")) {
            return Color.web("#5c2407");
        }
        if (terrainId.contains("golden_fissure")) {
            return Color.web("#92400e");
        }
        if (terrainId.contains("cracked_gold")) {
            return Color.web("#b47b21");
        }
        if (terrainId.contains("golden_cage")) {
            return Color.web("#854d0e");
        }
        if (terrainId.contains("obsidian_gold")) {
            return Color.web("#4c3c24");
        }
        if (terrainId.contains("gilded_marble")) {
            return Color.web("#9c7c48");
        }
        if (blocksSight || terrainId.contains("wall") || terrainId.contains("pillar")) {
            return Color.web("#3f3a37");
        }
        if (terrainId.contains("chasm")) {
            return Color.web("#1c241e");
        }
        if (terrainId.contains("rubble")) {
            return Color.web("#595047");
        }
        if (terrainId.contains("asphalt") || terrainId.contains("road")) {
            return Color.web("#3d3f42");
        }
        if (terrainId.contains("flagstone") || terrainId.contains("stone") || terrainId.contains("floor")) {
            return Color.web("#5c5750");
        }
        if (terrainId.contains("ramp")) {
            return Color.web("#696156");
        }
        if (terrainId.contains("blight") || terrainId.contains("mire") || terrainId.contains("corrupt")) {
            return Color.web("#343d31");
        }
        if (terrainId.contains("scorched") || terrainId.contains("ash") || terrainId.contains("waste")) {
            return Color.web("#48413a");
        }
        int hash = Math.abs(terrainId.hashCode());
        double r = 0.24 + ((hash & 0x1F) / 255.0);
        double g = 0.22 + (((hash >> 5) & 0x1F) / 255.0);
        double b = 0.20 + (((hash >> 10) & 0x1F) / 255.0);
        return new Color(r, g, b, 1.0);
    }

    private static int facingOffsetX(FacingDirection dir) {
        return switch (dir) {
            case NE, E, SE -> 1;
            case NW, W, SW -> -1;
            case N, S -> 0;
        };
    }

    private static int facingOffsetY(FacingDirection dir) {
        return switch (dir) {
            case SE, S, SW -> 1;
            case NE, N, NW -> -1;
            case E, W -> 0;
        };
    }

    private static void fillRect(PixelWriter pw, int imgW, int imgH, int x, int y, int rw, int rh, Color c) {
        int x0 = Math.max(0, x);
        int y0 = Math.max(0, y);
        int x1 = Math.min(imgW, x + rw);
        int y1 = Math.min(imgH, y + rh);
        for (int py = y0; py < y1; py++) {
            for (int px = x0; px < x1; px++) {
                pw.setColor(px, py, c);
            }
        }
    }

    private static void fillTrapezoid(
            PixelWriter pw, int imgW, int imgH, int centerX, int topY, int topW, int bottomW, int height, Color c) {
        for (int dy = 0; dy < height; dy++) {
            int py = topY + dy;
            if (py < 0 || py >= imgH) {
                continue;
            }
            double t = height <= 1 ? 1.0 : (double) dy / (height - 1);
            int halfSpan = (int) Math.round((topW + (bottomW - topW) * t) * 0.5);
            for (int px = Math.max(0, centerX - halfSpan); px < Math.min(imgW, centerX + halfSpan); px++) {
                Color shaded = px < centerX ? c : c.darker();
                pw.setColor(px, py, shaded);
            }
        }
    }

    private static void fillCircle(PixelWriter pw, int imgW, int imgH, int cx, int cy, int radius, Color c) {
        int r2 = radius * radius;
        for (int py = Math.max(0, cy - radius); py <= Math.min(imgH - 1, cy + radius); py++) {
            for (int px = Math.max(0, cx - radius); px <= Math.min(imgW - 1, cx + radius); px++) {
                int dx = px - cx;
                int dy = py - cy;
                if (dx * dx + dy * dy <= r2) {
                    pw.setColor(px, py, c);
                }
            }
        }
    }

    private static Color adjustBrightness(Color c, double delta) {
        double r = clamp01(c.getRed() + delta);
        double g = clamp01(c.getGreen() + delta);
        double b = clamp01(c.getBlue() + delta);
        return new Color(r, g, b, c.getOpacity());
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    private static double pseudoNoise(int x, int y, int seed) {
        int n = x * 374761393 + y * 668265263 + seed * 1442695041;
        n = (n ^ (n >> 13)) * 1274126177;
        return ((n ^ (n >> 16)) & 0x7FFFFFFF) / (double) Integer.MAX_VALUE;
    }

    private static String normalizeId(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        return raw.trim().toLowerCase(Locale.ROOT);
    }
}
