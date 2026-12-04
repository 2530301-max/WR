package com.whatremain.runtime.snapshot;

/**
 * Immutable read-model describing an actively equipped piece of gear for the HUD and character sheets.
 */
public record EquippedItemView(
        String slotLabelEs,
        String itemId,
        String displayName,
        int bonusAttack,
        int bonusArmor,
        int staminaCost
) {
}
