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

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Concrete visual asset catalog synthesizing crisp, dark-fantasy post-apocalyptic isometric tiles,
 * elevated cliff skirts, sight-blocking ruin walls, directional actor sprites, and item icons in memory.
 *
 * <p>Enables the Phase 1 playable slice to run immediately with zero external image files while exposing
 * the exact UV {@link SpriteFrame} lookup contract needed for external sprite atlases in later phases.
 */
public final class VisualAssetCatalog implements VisualAssetManager {

    private static final int TILE_W = (int) IsometricProjection.TILE_WIDTH;       // 64
    private static final int TILE_H = (int) IsometricProjection.TILE_HEIGHT;      // 32
    private static final int HALF_W = TILE_W / 2;                                 // 32
    private static final int HALF_H = TILE_H / 2;                                 // 16
    private static final int ELEV_PX = (int) IsometricProjection.ELEVATION_STEP;  // 16
    private static final int WALL_HEIGHT_PX = 44;

    private final Map<String, SpriteFrame> tileCache = new HashMap<>();
    private final Map<String, SpriteFrame> wallCache = new HashMap<>();
    private final Map<String, SpriteFrame> entityCache = new HashMap<>();
    private final Map<String, Image> itemIconCache = new HashMap<>();
    private long processedEventCount;

    @Override
    public SpriteFrame resolveTerrainTile(String terrainId, int elevation, boolean blocksSight) {
        int clampedElev = Math.max(0, Math.min(8, elevation));
        String normId = normalizeId(terrainId, "ash_wasteland");
        String key = normId + "|e=" + clampedElev + "|b=" + blocksSight;
        return tileCache.computeIfAbsent(key, k -> buildProceduralTerrainTile(normId, clampedElev, blocksSight));
    }

    @Override
    public SpriteFrame resolveWallBlock(String terrainId, int elevation) {
        int clampedElev = Math.max(0, Math.min(8, elevation));
        String normId = normalizeId(terrainId, "ruin_wall");
        String key = "wall|" + normId + "|e=" + clampedElev;
        return wallCache.computeIfAbsent(key, k -> buildProceduralWallColumn(normId));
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
                key, k -> buildProceduralEntitySprite(normId, safeKind, safeFacing, safeState, animPhase));
    }

    @Override
    public Image resolveItemIcon(String itemId) {
        String normId = normalizeId(itemId, "salvage");
        return itemIconCache.computeIfAbsent(normId, this::buildProceduralItemIcon);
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

    private SpriteFrame buildProceduralTerrainTile(String terrainId, int elevation, boolean blocksSight) {
        int skirtHeight = elevation * ELEV_PX + 4; // small lip even at z=0 for crisp ground thickness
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

        // Pivot is the center of the top diamond (HALF_W, HALF_H)
        return new SpriteFrame(image, 0, 0, TILE_W, imgH, HALF_W, HALF_H);
    }

    private SpriteFrame buildProceduralWallColumn(String terrainId) {
        int imgH = TILE_H + WALL_HEIGHT_PX;
        WritableImage image = new WritableImage(TILE_W, imgH);
        PixelWriter pw = image.getPixelWriter();

        Color roofColor = Color.web("#4b4642");
        Color leftWall = Color.web("#3b3633");
        Color rightWall = Color.web("#292523");
        Color rimColor = Color.web("#6b635b");
        int seed = terrainId.hashCode() ^ 0x55AA;

        // Roof diamond at top [0..TILE_H]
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

        // Extruded vertical wall faces from roof lower V down by WALL_HEIGHT_PX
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

        // Base tile center sits at (HALF_W, HALF_H + WALL_HEIGHT_PX)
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
            drawSupplyCrate(pw, w, h);
            return new SpriteFrame(image, 0, 0, w, h, w * 0.5, h - 6.0);
        }

        if (kind == EntityKind.PROP) {
            drawRuinedObelisk(pw, w, h, archetypeId.hashCode());
            return new SpriteFrame(image, 0, 0, w, h, w * 0.5, h - 6.0);
        }

        Color cloakColor = switch (kind) {
            case PLAYER -> Color.web("#3a5a6b");
            case ENEMY -> archetypeId.contains("raider") ? Color.web("#6e2c26") : Color.web("#4d5938");
            case NPC -> Color.web("#6c5837");
            default -> Color.web("#555555");
        };
        Color accentColor = switch (kind) {
            case PLAYER -> Color.web("#f2b652");
            case ENEMY -> Color.web("#e04848");
            case NPC -> Color.web("#67c7b8");
            default -> Color.web("#aaaaaa");
        };
        Color skinOrHood = kind == EntityKind.ENEMY ? Color.web("#8a9478") : Color.web("#d4b499");

        int bobY = (state == ActionState.MOVING && animPhase == 1) ? -2 : 0;
        int lungeX = (state == ActionState.ATTACKING && animPhase == 1) ? facingOffsetX(facing) * 3 : 0;
        int cx = w / 2 + lungeX;
        int footY = h - 6;

        // Boots / legs
        int stride = (state == ActionState.MOVING) ? (animPhase == 0 ? -2 : 2) : 0;
        fillRect(pw, w, h, cx - 6, footY - 12 + stride, 4, 12, Color.web("#231f1e"));
        fillRect(pw, w, h, cx + 2, footY - 12 - stride, 4, 12, Color.web("#231f1e"));

        // Torso / wasteland coat
        fillTrapezoid(pw, w, h, cx, footY - 34 + bobY, 12, 18, 23, cloakColor);
        // Shoulder mantle highlight
        fillRect(pw, w, h, cx - 8, footY - 35 + bobY, 16, 5, cloakColor.brighter());

        // Head / hood
        fillCircle(pw, w, h, cx, footY - 42 + bobY, 6, skinOrHood);
        fillCircle(pw, w, h, cx, footY - 44 + bobY, 6, cloakColor.darker());

        // Directional visor / eye / lantern indicator showing exact 8-way facing
        int dirX = facingOffsetX(facing);
        int dirY = facingOffsetY(facing);
        if (dirY >= 0) {
            // Facing camera hemisphere: glowing visor/eyes visible
            fillRect(pw, w, h, cx + dirX * 2 - 3, footY - 42 + bobY, 2, 2, accentColor);
            fillRect(pw, w, h, cx + dirX * 2 + 1, footY - 42 + bobY, 2, 2, accentColor);
        }
        // Weapon / lantern / staff held on facing side
        int handX = cx + (dirX != 0 ? dirX * 9 : 8);
        int handY = footY - 26 + bobY + dirY * 2;
        if (kind == EntityKind.PLAYER) {
            // Survivor blade + warm lantern glint
            fillRect(pw, w, h, handX - 2, handY - 8, 3, 12, Color.web("#cfd6de"));
            fillCircle(pw, w, h, cx - (dirX != 0 ? dirX * 8 : 7), handY + 2, 3, accentColor);
        } else if (kind == EntityKind.ENEMY) {
            fillRect(pw, w, h, handX - 2, handY - 10, 3, 13, accentColor);
        } else {
            // NPC chronicler staff
            fillRect(pw, w, h, handX - 1, footY - 44 + bobY, 2, 38, Color.web("#8d6e48"));
            fillCircle(pw, w, h, handX, footY - 45 + bobY, 3, accentColor);
        }

        return new SpriteFrame(image, 0, 0, w, h, w * 0.5, footY);
    }

    private Image buildProceduralItemIcon(String itemId) {
        int size = 28;
        WritableImage icon = new WritableImage(size, size);
        PixelWriter pw = icon.getPixelWriter();
        Color primary = itemId.contains("salve") || itemId.contains("med") || itemId.contains("stim")
                ? Color.web("#c94a4a")
                : itemId.contains("purif") || itemId.contains("tonic")
                ? Color.web("#4ea89c")
                : Color.web("#c9973e");
        fillCircle(pw, size, size, size / 2, size / 2, 9, primary);
        fillCircle(pw, size, size, size / 2 - 2, size / 2 - 2, 3, primary.brighter());
        return icon;
    }

    private static void drawSupplyCrate(PixelWriter pw, int w, int h) {
        int cx = w / 2;
        int base = h - 6;
        fillTrapezoid(pw, w, h, cx, base - 18, 22, 22, 16, Color.web("#6b4f31"));
        fillRect(pw, w, h, cx - 11, base - 19, 22, 4, Color.web("#8c6943"));
        fillRect(pw, w, h, cx - 3, base - 14, 6, 5, Color.web("#e8b04b"));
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

    private static Color chooseTerrainBaseColor(String terrainId, boolean blocksSight) {
        if (blocksSight || terrainId.contains("wall") || terrainId.contains("pillar")) {
            return Color.web("#3f3a37");
        }
        if (terrainId.contains("road") || terrainId.contains("stone") || terrainId.contains("floor")) {
            return Color.web("#56524d");
        }
        if (terrainId.contains("blight") || terrainId.contains("mire") || terrainId.contains("corrupt")) {
            return Color.web("#343d31");
        }
        if (terrainId.contains("rock") || terrainId.contains("ridge") || terrainId.contains("cliff")) {
            return Color.web("#61584f");
        }
        if (terrainId.contains("ash") || terrainId.contains("waste") || terrainId.contains("dirt")) {
            return Color.web("#48423b");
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
