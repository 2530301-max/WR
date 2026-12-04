package com.whatremain.runtime;

import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted right when the player completes Level 5, signaling the presentation layer
 * to play the dramatic Herebos Fiel Treasure Hall cutscene before transitioning directly
 * into the live boss combat inside the Golden Hall.
 */
public record HerebosEncounterTriggeredEvent(
        CharacterClassId playerClassId
) implements GameEvent {
}
