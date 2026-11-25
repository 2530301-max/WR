package com.whatremain.runtime.snapshot;

import java.util.List;

/**
 * Immutable read-model for the player's survival HUD, inventory bar, and active dialogue panel.
 */
public record PlayerHudView(
        long playerId,
        int hp,
        int maxHp,
        int stamina,
        int maxStamina,
        int corruption,
        int maxCorruption,
        int level,
        int xp,
        List<ItemSlotView> inventory,
        ActiveDialogueView activeDialogue
) {
    public PlayerHudView {
        inventory = inventory == null ? List.of() : List.copyOf(inventory);
    }
}
