package com.whatremain.world.component;

import com.whatremain.kernel.ecs.Component;
import com.whatremain.world.coord.GridCoord;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.List;

/**
 * Stores an entity's movement speed, A* waypoint queue, or instantaneous directional velocity.
 */
public final class NavigationComponent implements Component {

    private final double moveSpeedTilesPerSecond;
    private final Deque<GridCoord> waypoints = new ArrayDeque<>();
    private double directionDx;
    private double directionDy;

    public NavigationComponent(double moveSpeedTilesPerSecond) {
        if (moveSpeedTilesPerSecond < 0) {
            throw new IllegalArgumentException("moveSpeedTilesPerSecond must be >= 0");
        }
        this.moveSpeedTilesPerSecond = moveSpeedTilesPerSecond;
    }

    public double moveSpeedTilesPerSecond() {
        return moveSpeedTilesPerSecond;
    }

    public void setPath(Collection<GridCoord> path) {
        waypoints.clear();
        waypoints.addAll(path);
        directionDx = 0.0;
        directionDy = 0.0;
    }

    public void setDirectionalInput(double dx, double dy) {
        waypoints.clear();
        double len = Math.hypot(dx, dy);
        if (len > 1e-6) {
            this.directionDx = dx / len;
            this.directionDy = dy / len;
        } else {
            this.directionDx = 0.0;
            this.directionDy = 0.0;
        }
    }

    public void stop() {
        waypoints.clear();
        directionDx = 0.0;
        directionDy = 0.0;
    }

    public GridCoord peekWaypoint() {
        return waypoints.peekFirst();
    }

    public GridCoord pollWaypoint() {
        return waypoints.pollFirst();
    }

    public List<GridCoord> remainingWaypoints() {
        return List.copyOf(waypoints);
    }

    public double directionDx() {
        return directionDx;
    }

    public double directionDy() {
        return directionDy;
    }

    public boolean hasActiveMovement() {
        return !waypoints.isEmpty() || Math.abs(directionDx) > 1e-6 || Math.abs(directionDy) > 1e-6;
    }
}
