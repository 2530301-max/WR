package com.whatremain.javafx.iso;

/**
 * Immutable continuous 3D point in logical world space.
 *
 * @param worldX continuous column-axis position
 * @param worldY continuous row-axis position
 * @param worldZ elevation level (0 = base ground)
 */
public record WorldPoint(double worldX, double worldY, double worldZ) {
}
