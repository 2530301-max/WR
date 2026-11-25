package com.whatremain.world;

import com.whatremain.kernel.asset.AssetId;
import com.whatremain.world.coord.CompassDirection;
import com.whatremain.world.coord.GridCoord;
import com.whatremain.world.map.IsometricMap;
import com.whatremain.world.map.TerrainDefinition;
import com.whatremain.world.pathfinding.AStarPathfinder;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class IsometricMapAndPathfindingTest {

    private static final TerrainDefinition FLOOR = new TerrainDefinition(
            "floor", AssetId.of("terrain:floor"), true, false, 0);
    private static final TerrainDefinition WALL = new TerrainDefinition(
            "wall", AssetId.of("terrain:wall"), false, true, 0);

    @Test
    public void compassDirectionQuantizesAllEightOctants() {
        assertEquals(CompassDirection.E, CompassDirection.fromDelta(1, 0));
        assertEquals(CompassDirection.SE, CompassDirection.fromDelta(1, 1));
        assertEquals(CompassDirection.S, CompassDirection.fromDelta(0, 1));
        assertEquals(CompassDirection.SW, CompassDirection.fromDelta(-1, 1));
        assertEquals(CompassDirection.W, CompassDirection.fromDelta(-1, 0));
        assertEquals(CompassDirection.NW, CompassDirection.fromDelta(-1, -1));
        assertEquals(CompassDirection.N, CompassDirection.fromDelta(0, -1));
        assertEquals(CompassDirection.NE, CompassDirection.fromDelta(1, -1));
    }

    @Test
    public void canStepPreventsCliffJumpsAndDiagonalCornerCutting() {
        IsometricMap map = new IsometricMap(6, 6, FLOOR);
        map.setTile(2, 2, 2, FLOOR); // sheer elevation 2 cliff next to elevation 0
        map.setTile(2, 1, 1, FLOOR); // ramp elevation 1

        // Direct step 0 -> 2 is forbidden
        assertFalse(map.canStep(new GridCoord(1, 2), new GridCoord(2, 2)));
        // Step 0 -> 1 -> 2 is valid
        assertTrue(map.canStep(new GridCoord(1, 1), new GridCoord(2, 1)));
        assertTrue(map.canStep(new GridCoord(2, 1), new GridCoord(2, 2)));

        // Diagonal corner-cutting next to a wall is forbidden
        map.setTile(4, 3, 0, WALL);
        assertFalse(map.canStep(new GridCoord(3, 3), new GridCoord(4, 4)));
    }

    @Test
    public void lineOfSightDetectsWallsAndHighRidges() {
        IsometricMap map = new IsometricMap(8, 8, FLOOR);
        assertTrue(map.hasLineOfSight(new GridCoord(1, 1), new GridCoord(6, 1)));

        // Place sight-blocking wall in the middle
        map.setTile(3, 1, 0, WALL);
        assertFalse(map.hasLineOfSight(new GridCoord(1, 1), new GridCoord(6, 1)));

        // High ridge (elevation 3 between two elevation 0 observers) blocks sight even if walkable
        map.setTile(3, 4, 3, FLOOR);
        assertFalse(map.hasLineOfSight(new GridCoord(1, 4), new GridCoord(6, 4)));
    }

    @Test
    public void aStarNavigatesAroundWallsClimbsRampsAndAvoidsDynamicBlockers() {
        IsometricMap map = new IsometricMap(8, 8, FLOOR);
        // Vertical wall with gap at row 5
        for (int r = 0; r <= 4; r++) {
            map.setTile(3, r, 2, WALL);
        }
        // Elevated platform at (6, 2) reachable via ramp at (6, 3)
        map.setTile(6, 2, 2, FLOOR);
        map.setTile(5, 2, 2, WALL);
        map.setTile(6, 3, 1, FLOOR);

        AStarPathfinder pathfinder = new AStarPathfinder();
        GridCoord start = new GridCoord(1, 1);
        GridCoord goal = new GridCoord(6, 2);

        List<GridCoord> path = pathfinder.findPath(map, start, goal, Set.of());
        assertFalse(path.isEmpty(), "Expected valid A* path around wall and up ramp");
        assertEquals(goal, path.getLast());

        // Verify every step along path satisfies map.canStep
        GridCoord prev = start;
        for (GridCoord step : path) {
            assertTrue(map.canStep(prev, step), "Invalid step from " + prev + " to " + step);
            prev = step;
        }

        // Blocking the only gap at (3, 5) + below makes goal unreachable if wall extends to bottom
        map.setTile(3, 6, 2, WALL);
        map.setTile(3, 7, 2, WALL);
        List<GridCoord> blockedByEntity = pathfinder.findPath(map, start, goal, Set.of(new GridCoord(3, 5)));
        assertTrue(blockedByEntity.isEmpty(), "Dynamic blocker sealing the choke point should block path");
    }
}
