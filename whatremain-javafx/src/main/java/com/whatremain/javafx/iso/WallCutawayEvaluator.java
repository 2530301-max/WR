package com.whatremain.javafx.iso;

/**
 * Evaluates Fallout/Diablo-style wall and ruin cutaway translucency so tall sight-blocking
 * structures standing in front of the player fade smoothly to reveal the survivor behind them.
 */
public final class WallCutawayEvaluator {

    public static final double MIN_CUTAWAY_ALPHA = 0.28;
    public static final double CUTAWAY_ISO_RADIUS_X = 72.0;
    public static final double CUTAWAY_ISO_RADIUS_Y = 56.0;
    public static final double MAX_WORLD_OCCLUSION_DISTANCE = 4.5;
    private static final double PLAYER_TORSO_ISO_OFFSET_Y = 24.0;
    private static final double WALL_BODY_ISO_OFFSET_Y = 24.0;

    private WallCutawayEvaluator() {
    }

    /**
     * Computes the opacity multiplier in {@code [MIN_CUTAWAY_ALPHA, 1.0]} for a candidate renderable item.
     */
    public static double computeAlpha(
            RenderableItem item,
            double playerWorldX,
            double playerWorldY,
            double playerWorldZ) {
        if (!item.occluder()) {
            return 1.0;
        }

        double playerDepth = playerWorldX + playerWorldY;
        if (item.frontDepth() <= playerDepth + 0.05) {
            return 1.0;
        }

        double dxWorld = item.centerWorldX() - playerWorldX;
        double dyWorld = item.centerWorldY() - playerWorldY;
        if (Math.hypot(dxWorld, dyWorld) > MAX_WORLD_OCCLUSION_DISTANCE) {
            return 1.0;
        }

        ScreenPoint playerIso = IsometricProjection.worldToIso(playerWorldX, playerWorldY, playerWorldZ);
        ScreenPoint itemIso = IsometricProjection.worldToIso(
                item.centerWorldX(), item.centerWorldY(), item.worldZ());

        double playerTorsoY = playerIso.y() - PLAYER_TORSO_ISO_OFFSET_Y;
        double wallCenterY = itemIso.y() - WALL_BODY_ISO_OFFSET_Y;

        double normX = (itemIso.x() - playerIso.x()) / CUTAWAY_ISO_RADIUS_X;
        double normY = (wallCenterY - playerTorsoY) / CUTAWAY_ISO_RADIUS_Y;
        double distNorm = Math.hypot(normX, normY);
        if (distNorm >= 1.0) {
            return 1.0;
        }

        double t = smoothstep(0.35, 1.0, distNorm);
        return MIN_CUTAWAY_ALPHA + (1.0 - MIN_CUTAWAY_ALPHA) * t;
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double clamped = Math.max(0.0, Math.min(1.0, (x - edge0) / (edge1 - edge0)));
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
