package com.whatremain.runtime.snapshot;

import com.whatremain.runtime.CharacterClassId;

import java.util.List;
import java.util.Objects;

/**
 * Immutable read-model describing a selectable ARPG class, its normalized ratings,
 * signature starting skill, starting equipment summary, and core base stats.
 */
public record CharacterClassView(
        CharacterClassId classId,
        String archetypeId,
        String displayName,
        String roleTitle,
        String description,
        CharacterStatsBarView ratings,
        StartingSkillView startingSkill,
        int baseHp,
        int baseStamina,
        double moveSpeed,
        List<String> startingLoadoutLines
) {
    public CharacterClassView {
        Objects.requireNonNull(classId, "classId");
        Objects.requireNonNull(archetypeId, "archetypeId");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(roleTitle, "roleTitle");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(ratings, "ratings");
        Objects.requireNonNull(startingSkill, "startingSkill");
        startingLoadoutLines = startingLoadoutLines == null ? List.of() : List.copyOf(startingLoadoutLines);
        if (baseHp <= 0 || baseStamina <= 0 || moveSpeed <= 0.0) {
            throw new IllegalArgumentException("Base stats must be strictly positive");
        }
    }

    public CharacterClassView(
            CharacterClassId classId,
            String archetypeId,
            String displayName,
            String roleTitle,
            String description,
            CharacterStatsBarView ratings,
            StartingSkillView startingSkill,
            int baseHp,
            int baseStamina,
            double moveSpeed
    ) {
        this(classId, archetypeId, displayName, roleTitle, description, ratings, startingSkill,
                baseHp, baseStamina, moveSpeed, List.of());
    }
}
