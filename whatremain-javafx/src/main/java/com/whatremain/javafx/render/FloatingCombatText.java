package com.whatremain.javafx.render;

import javafx.scene.paint.Color;

/**
 * Ephemeral world-space combat / interaction feedback label driven by {@code GameEvent}s.
 */
public final class FloatingCombatText {

    private final String text;
    private final Color color;
    private final double worldX;
    private final double worldY;
    private final double worldZ;
    private final double durationSeconds;
    private double elapsedSeconds;

    public FloatingCombatText(
            String text,
            Color color,
            double worldX,
            double worldY,
            double worldZ,
            double durationSeconds) {
        this.text = text;
        this.color = color;
        this.worldX = worldX;
        this.worldY = worldY;
        this.worldZ = worldZ;
        this.durationSeconds = Math.max(0.2, durationSeconds);
    }

    public boolean advance(double dtSeconds) {
        elapsedSeconds += Math.max(0.0, dtSeconds);
        return elapsedSeconds < durationSeconds;
    }

    public double progress() {
        return Math.min(1.0, elapsedSeconds / durationSeconds);
    }

    public double opacity() {
        double p = progress();
        return p < 0.65 ? 1.0 : Math.max(0.0, 1.0 - (p - 0.65) / 0.35);
    }

    public double verticalRisePixels() {
        return progress() * 28.0;
    }

    public String getText() {
        return text;
    }

    public Color getColor() {
        return color;
    }

    public double getWorldX() {
        return worldX;
    }

    public double getWorldY() {
        return worldY;
    }

    public double getWorldZ() {
        return worldZ;
    }
}
