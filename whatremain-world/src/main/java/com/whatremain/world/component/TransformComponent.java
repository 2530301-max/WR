package com.whatremain.world.component;

import com.whatremain.kernel.ecs.Component;
import com.whatremain.world.coord.CompassDirection;
import com.whatremain.world.coord.WorldPos;

import java.util.Objects;

/**
 * Spatial position, orientation, and tile-occupancy flag of an entity.
 */
public final class TransformComponent implements Component {

    private WorldPos position;
    private CompassDirection facing;
    private final boolean blocksTile;

    public TransformComponent(WorldPos position, CompassDirection facing, boolean blocksTile) {
        this.position = Objects.requireNonNull(position, "position");
        this.facing = Objects.requireNonNull(facing, "facing");
        this.blocksTile = blocksTile;
    }

    public WorldPos position() {
        return position;
    }

    public void setPosition(WorldPos position) {
        this.position = Objects.requireNonNull(position, "position");
    }

    public CompassDirection facing() {
        return facing;
    }

    public void setFacing(CompassDirection facing) {
        this.facing = Objects.requireNonNull(facing, "facing");
    }

    public boolean blocksTile() {
        return blocksTile;
    }
}
