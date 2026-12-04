package com.whatremain.runtime;

import com.whatremain.kernel.event.GameEvent;

/**
 * Emitted when the player activates their class-specific starting skill.
 */
public record ClassAbilityUsedEvent(
        long entityId,
        CharacterClassId classId,
        String skillId,
        String skillName
) implements GameEvent {
}
