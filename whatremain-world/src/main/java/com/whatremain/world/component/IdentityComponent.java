package com.whatremain.world.component;

import com.whatremain.kernel.ecs.Component;

import java.util.Objects;

/**
 * Logical archetype and display metadata for an entity.
 */
public final class IdentityComponent implements Component {

    private final String archetypeId;
    private final String displayName;
    private final LogicalRole role;

    public IdentityComponent(String archetypeId, String displayName, LogicalRole role) {
        this.archetypeId = Objects.requireNonNull(archetypeId, "archetypeId");
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        this.role = Objects.requireNonNull(role, "role");
    }

    public String archetypeId() {
        return archetypeId;
    }

    public String displayName() {
        return displayName;
    }

    public LogicalRole role() {
        return role;
    }
}
