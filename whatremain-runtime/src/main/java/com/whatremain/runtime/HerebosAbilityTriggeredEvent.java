package com.whatremain.runtime;

import com.whatremain.kernel.event.GameEvent;

import java.util.List;
import java.util.Objects;

/**
 * Pure domain event emitted whenever dungeon boss Herebos Fiel telegraphs or executes
 * one of his golden arena mechanics (Jaula de Oro, Gold Splash, Sofocación Dorada).
 */
public record HerebosAbilityTriggeredEvent(
        String abilityId,
        String abilityNameEs,
        int bossPhase,
        List<AffectedTile> affectedTiles
) implements GameEvent {

    public record AffectedTile(int col, int row) {
    }

    public HerebosAbilityTriggeredEvent {
        abilityId = Objects.requireNonNull(abilityId, "abilityId");
        abilityNameEs = Objects.requireNonNull(abilityNameEs, "abilityNameEs");
        bossPhase = Math.max(1, bossPhase);
        affectedTiles = affectedTiles == null ? List.of() : List.copyOf(affectedTiles);
    }
}
