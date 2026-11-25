package com.whatremain.world.coord;

/**
 * Continuous 3D logical world coordinate independent of screen pixel resolution or camera projection.
 * Tile {@code (col, row)} spans {@code [col, col + 1) x [row, row + 1)} with center {@code (col + 0.5, row + 0.5)}.
 * {@code z} represents continuous logical elevation matching tile elevation steps.
 */
public record WorldPos(double x, double y, double z) {

    public WorldPos {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("WorldPos coordinates must be finite numbers");
        }
    }

    public double distanceTo2D(WorldPos other) {
        return Math.hypot(this.x - other.x, this.y - other.y);
    }

    public double distanceTo3D(WorldPos other) {
        double dx = this.x - other.x;
        double dy = this.y - other.y;
        double dz = this.z - other.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public WorldPos add(double dx, double dy, double dz) {
        return new WorldPos(x + dx, y + dy, z + dz);
    }

    public WorldPos withZ(double newZ) {
        return new WorldPos(x, y, newZ);
    }

    public GridCoord toGridCoord() {
        return new GridCoord((int) Math.floor(x), (int) Math.floor(y));
    }
}
