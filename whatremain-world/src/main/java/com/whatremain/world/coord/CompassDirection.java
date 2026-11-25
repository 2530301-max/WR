package com.whatremain.world.coord;

/**
 * Eight-way compass orientation in logical grid space (+x = East, +y = South).
 */
public enum CompassDirection {
    N(0, -1),
    NE(1, -1),
    E(1, 0),
    SE(1, 1),
    S(0, 1),
    SW(-1, 1),
    W(-1, 0),
    NW(-1, -1);

    private final int dCol;
    private final int dRow;

    CompassDirection(int dCol, int dRow) {
        this.dCol = dCol;
        this.dRow = dRow;
    }

    public int dCol() {
        return dCol;
    }

    public int dRow() {
        return dRow;
    }

    public static CompassDirection fromDelta(double dx, double dy) {
        if (Math.abs(dx) < 1e-6 && Math.abs(dy) < 1e-6) {
            return S;
        }
        double angle = Math.atan2(dy, dx); // [-pi, pi], 0 = E, pi/2 = S, -pi/2 = N
        int octant = (int) Math.round(8.0 * angle / (2.0 * Math.PI) + 8.0) % 8;
        return switch (octant) {
            case 0 -> E;
            case 1 -> SE;
            case 2 -> S;
            case 3 -> SW;
            case 4 -> W;
            case 5 -> NW;
            case 6 -> N;
            case 7 -> NE;
            default -> S;
        };
    }
}
