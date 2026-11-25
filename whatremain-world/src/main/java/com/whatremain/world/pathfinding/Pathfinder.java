package com.whatremain.world.pathfinding;

import com.whatremain.world.coord.GridCoord;
import com.whatremain.world.map.IsometricMap;

import java.util.List;
import java.util.Set;

/**
 * Navigation pathfinder over an {@link IsometricMap}.
 */
public interface Pathfinder {

    /**
     * Computes an ordered path of waypoints excluding {@code start} and ending at {@code goal}.
     * Returns an empty list if {@code start.equals(goal)} or if {@code goal} is unreachable.
     */
    List<GridCoord> findPath(IsometricMap map, GridCoord start, GridCoord goal, Set<GridCoord> dynamicBlocked);
}
