package com.whatremain.inventory.item;

import com.whatremain.kernel.asset.AssetId;
import com.whatremain.kernel.asset.Definition;

import java.util.Objects;
import java.util.Optional;

/**
 * Immutable catalog definition of an item.
 */
public record ItemDefinition(
        String id,
        String displayName,
        ItemCategory category,
        AssetId iconAsset,
        double unitWeight,
        int maxStack,
        Optional<EquipmentSlot> equipSlot,
        ItemEffect effect
) implements Definition<String> {

    public ItemDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(iconAsset, "iconAsset");
        Objects.requireNonNull(equipSlot, "equipSlot");
        Objects.requireNonNull(effect, "effect");
        if (id.isBlank() || displayName.isBlank()) {
            throw new IllegalArgumentException("Item id and displayName must not be blank");
        }
        if (unitWeight < 0.0) {
            throw new IllegalArgumentException("unitWeight must be >= 0");
        }
        if (maxStack < 1) {
            throw new IllegalArgumentException("maxStack must be >= 1");
        }
    }

    public boolean isUsable() {
        return category == ItemCategory.CONSUMABLE || equipSlot.isPresent();
    }
}
