package com.whatremain.inventory.item;

import com.whatremain.kernel.asset.AssetId;
import com.whatremain.kernel.asset.Definition;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable catalog definition of an item, including thematic {@link ItemStyle}
 * and optional class restriction tags (empty = unrestricted).
 */
public record ItemDefinition(
        String id,
        String displayName,
        ItemCategory category,
        AssetId iconAsset,
        double unitWeight,
        int maxStack,
        Optional<EquipmentSlot> equipSlot,
        ItemEffect effect,
        ItemStyle style,
        Set<String> allowedClassTags
) implements Definition<String> {

    public ItemDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(iconAsset, "iconAsset");
        Objects.requireNonNull(equipSlot, "equipSlot");
        Objects.requireNonNull(effect, "effect");
        style = style == null ? ItemStyle.UNIVERSAL : style;
        allowedClassTags = allowedClassTags == null ? Set.of() : Set.copyOf(allowedClassTags);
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

    public ItemDefinition(
            String id,
            String displayName,
            ItemCategory category,
            AssetId iconAsset,
            double unitWeight,
            int maxStack,
            Optional<EquipmentSlot> equipSlot,
            ItemEffect effect
    ) {
        this(id, displayName, category, iconAsset, unitWeight, maxStack, equipSlot, effect,
                ItemStyle.UNIVERSAL, Set.of());
    }

    public boolean isUsable() {
        return category == ItemCategory.CONSUMABLE || equipSlot.isPresent();
    }

    public boolean isMagical() {
        return style == ItemStyle.MAGICAL;
    }

    public boolean isUsableByClass(String classTag, boolean requiresMagicalOnly) {
        if (!isUsable()) {
            return false;
        }
        if (requiresMagicalOnly && !isMagical()) {
            return false;
        }
        return allowedClassTags.isEmpty() || (classTag != null && allowedClassTags.contains(classTag));
    }
}
