package com.whatremain.kernel.ecs;

import com.whatremain.kernel.command.CommandQueue;
import com.whatremain.kernel.event.EventBus;

import java.util.Objects;

/**
 * Execution context passed to every {@link GameSystem} during a simulation tick.
 */
public record SystemContext(
        EntityWorld world,
        CommandQueue commands,
        EventBus events,
        long tickNumber
) {
    public SystemContext {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(commands, "commands");
        Objects.requireNonNull(events, "events");
    }
}
