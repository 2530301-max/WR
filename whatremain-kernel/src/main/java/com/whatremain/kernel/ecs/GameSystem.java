package com.whatremain.kernel.ecs;

/**
 * Pure domain simulation processor operating on components within {@link EntityWorld}.
 */
@FunctionalInterface
public interface GameSystem {
    void update(SystemContext context, double deltaSeconds);
}
