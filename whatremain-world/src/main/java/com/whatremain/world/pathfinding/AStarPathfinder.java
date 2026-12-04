package com.whatremain.world.pathfinding;

import com.whatremain.world.coord.GridCoord;
import com.whatremain.world.map.IsometricMap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Deterministic 8-directional A* pathfinder with octile distance heuristic,
 * elevation climb penalties, anti-corner-cutting, and dynamic blocker avoidance.
 */
public final class AStarPathfinder implements Pathfinder {

    private static final double CARDINAL_COST = 1.0;
    private static final double DIAGONAL_COST = Math.sqrt(2.0);
    private static final double ELEVATION_STEP_PENALTY = 0.35;

    private final int maxExpandedNodes;

    public AStarPathfinder() {
        this(8192);
    }

    public AStarPathfinder(int maxExpandedNodes) {
        if (maxExpandedNodes <= 0) {
            throw new IllegalArgumentException("maxExpandedNodes must be positive");
        }
        this.maxExpandedNodes = maxExpandedNodes;
    }

    @Override
    public List<GridCoord> findPath(IsometricMap map, GridCoord start, GridCoord goal, Set<GridCoord> dynamicBlocked) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(goal, "goal");
        Set<GridCoord> blocked = dynamicBlocked == null ? Set.of() : dynamicBlocked;

        if (!map.inBounds(start) || !map.isWalkable(goal) || blocked.contains(goal)) {
            return List.of();
        }
        if (start.equals(goal)) {
            return List.of();
        }

        Map<GridCoord, Double> gScore = new HashMap<>();
        Map<GridCoord, GridCoord> cameFrom = new HashMap<>();
        Set<GridCoord> closed = new HashSet<>();

        PriorityQueue<NodeRecord> open = new PriorityQueue<>(
                Comparator.comparingDouble(NodeRecord::fScore)
                        .thenComparingDouble(NodeRecord::hScore)
                        .thenComparingInt(n -> n.coord().row())
                        .thenComparingInt(n -> n.coord().col())
        );

        double initialH = octileHeuristic(start, goal);
        gScore.put(start, 0.0);
        open.add(new NodeRecord(start, initialH, initialH));

        int expanded = 0;
        while (!open.isEmpty() && expanded < maxExpandedNodes) {
            NodeRecord current = open.poll();
            GridCoord currCoord = current.coord();
            if (!closed.add(currCoord)) {
                continue;
            }
            if (currCoord.equals(goal)) {
                return reconstructPath(cameFrom, start, goal);
            }
            expanded++;

            double currentG = gScore.get(currCoord);
            int currElevation = map.tileAt(currCoord).elevation();

            for (GridCoord neighbor : currCoord.neighbors8()) {
                if (closed.contains(neighbor) || blocked.contains(neighbor)) {
                    continue;
                }
                if (!map.canStep(currCoord, neighbor)) {
                    continue;
                }
                boolean diagonal = neighbor.col() != currCoord.col() && neighbor.row() != currCoord.row();
                if (diagonal) {
                    GridCoord sideA = new GridCoord(neighbor.col(), currCoord.row());
                    GridCoord sideB = new GridCoord(currCoord.col(), neighbor.row());
                    if (blocked.contains(sideA) || blocked.contains(sideB)) {
                        continue;
                    }
                }
                double baseStep = diagonal ? DIAGONAL_COST : CARDINAL_COST;
                int elevDiff = Math.abs(map.tileAt(neighbor).elevation() - currElevation);
                double tentativeG = currentG + baseStep + (elevDiff * ELEVATION_STEP_PENALTY);

                if (tentativeG < gScore.getOrDefault(neighbor, Double.POSITIVE_INFINITY)) {
                    cameFrom.put(neighbor, currCoord);
                    gScore.put(neighbor, tentativeG);
                    double h = octileHeuristic(neighbor, goal);
                    open.add(new NodeRecord(neighbor, tentativeG + h, h));
                }
            }
        }
        return List.of();
    }

    private static double octileHeuristic(GridCoord a, GridCoord b) {
        int dx = Math.abs(a.col() - b.col());
        int dy = Math.abs(a.row() - b.row());
        return CARDINAL_COST * (dx + dy) + (DIAGONAL_COST - 2.0 * CARDINAL_COST) * Math.min(dx, dy);
    }

    private static List<GridCoord> reconstructPath(Map<GridCoord, GridCoord> cameFrom, GridCoord start, GridCoord goal) {
        List<GridCoord> path = new ArrayList<>();
        GridCoord cursor = goal;
        while (cursor != null && !cursor.equals(start)) {
            path.add(cursor);
            cursor = cameFrom.get(cursor);
        }
        Collections.reverse(path);
        return List.copyOf(path);
    }

    private record NodeRecord(GridCoord coord, double fScore, double hScore) {
    }
}
