package com.whatremain.inventory.item;

import java.util.Objects;

/**
 * Immutable stack of identical items.
 */
public record ItemStack(ItemDefinition item, int quantity) {

    public ItemStack {
        Objects.requireNonNull(item, "item");
        if (quantity <= 0) {
            throw new IllegalArgumentException("ItemStack quantity must be positive, got: " + quantity);
        }
    }

    public double totalWeight() {
        return item.unitWeight() * quantity;
    }
}
