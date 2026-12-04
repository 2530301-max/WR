package com.whatremain.runtime.snapshot;

/**
 * Normalized 0..100 comparative attribute bars displayed on the character selection screen.
 */
public record CharacterStatsBarView(
        int vitality,
        int physicalPower,
        int magicPower,
        int defense,
        int agility,
        int critical
) {
    public CharacterStatsBarView {
        validate("vitality", vitality);
        validate("physicalPower", physicalPower);
        validate("magicPower", magicPower);
        validate("defense", defense);
        validate("agility", agility);
        validate("critical", critical);
    }

    private static void validate(String name, int value) {
        if (value < 0 || value > 100) {
            throw new IllegalArgumentException(name + " must be within [0, 100], got: " + value);
        }
    }
}
