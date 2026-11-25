package com.whatremain.kernel.ecs;

/**
 * Strongly-typed, lightweight identifier for an entity inside an {@link EntityWorld}.
 */
public record EntityId(long value) implements Comparable<EntityId> {

    public EntityId {
        if (value <= 0) {
            throw new IllegalArgumentException("EntityId value must be positive, got: " + value);
        }
    }

    @Override
    public int compareTo(EntityId other) {
        return Long.compare(this.value, other.value);
    }
}
