package com.whatremain.runtime.snapshot;

import java.util.Objects;

/**
 * Read-model metadata for a character class's signature starting skill.
 */
public record StartingSkillView(
        String skillId,
        String name,
        String description,
        double cooldownSeconds,
        int staminaCost
) {
    public StartingSkillView {
        Objects.requireNonNull(skillId, "skillId");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
        if (cooldownSeconds <= 0.0) {
            throw new IllegalArgumentException("cooldownSeconds must be positive");
        }
        if (staminaCost < 0) {
            throw new IllegalArgumentException("staminaCost must be non-negative");
        }
    }
}
