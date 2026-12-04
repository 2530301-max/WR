package com.whatremain.runtime;

import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted at the moment Herebos Fiel is defeated: he begins laughing and warns the hero
 * that even if they defeat Malakor, everything will be lost by their own signature weapon
 * (staff, sword, or dagger depending on class).
 */
public record HerebosFinalWordsEvent(
        CharacterClassId playerClassId,
        String weaponWordEs,
        String laughAndWarningEs
) implements GameEvent {

    public static HerebosFinalWordsEvent forClass(CharacterClassId classId) {
        return switch (classId) {
            case MAGE -> new HerebosFinalWordsEvent(
                    classId,
                    "báculo",
                    "¡Ja, ja, ja...! Aunque llegues a derrotar a mi amo, no habrá nada que salvar... "
                            + "¡Todo lo que amas lo perderás por tu mismo báculo!"
            );
            case PALADIN -> new HerebosFinalWordsEvent(
                    classId,
                    "espada",
                    "¡Ja, ja, ja...! Aunque llegues a derrotar a mi amo, no habrá nada que salvar... "
                            + "¡Todo lo que amas lo perderás por tu misma espada!"
            );
            case ROGUE -> new HerebosFinalWordsEvent(
                    classId,
                    "daga",
                    "¡Ja, ja, ja...! Aunque llegues a derrotar a mi amo, no habrá nada que salvar... "
                            + "¡Todo lo que amas lo perderás por tu misma daga!"
            );
        };
    }
}
