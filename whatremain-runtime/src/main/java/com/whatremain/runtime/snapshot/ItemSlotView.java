package com.whatremain.runtime.snapshot;

/**
 * Immutable read-model for an occupied player inventory slot.
 */
public record ItemSlotView(
        int slotIndex,
        String itemId,
        String displayName,
        int quantity,
        boolean usable
) {
}
