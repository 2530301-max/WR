package com.whatremain.inventory.component;

import com.whatremain.inventory.item.EquipmentSlot;
import com.whatremain.inventory.item.ItemDefinition;
import com.whatremain.kernel.ecs.Component;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Active equipped gear providing attack and armor modifiers.
 */
public final class EquipmentComponent implements Component {

    private final EnumMap<EquipmentSlot, ItemDefinition> equipped = new EnumMap<>(EquipmentSlot.class);

    public Optional<ItemDefinition> equip(ItemDefinition item) {
        Objects.requireNonNull(item, "item");
        EquipmentSlot slot = item.equipSlot().orElseThrow(() ->
                new IllegalArgumentException("Item is not equippable: " + item.id()));
        return Optional.ofNullable(equipped.put(slot, item));
    }

    public Optional<ItemDefinition> unequip(EquipmentSlot slot) {
        return Optional.ofNullable(equipped.remove(slot));
    }

    public Optional<ItemDefinition> equippedIn(EquipmentSlot slot) {
        return Optional.ofNullable(equipped.get(slot));
    }

    public Map<EquipmentSlot, ItemDefinition> allEquipped() {
        return Collections.unmodifiableMap(equipped);
    }

    public int totalBonusAttack() {
        return equipped.values().stream()
                .mapToInt(i -> i.effect().bonusAttack())
                .sum();
    }

    public int totalBonusArmor() {
        return equipped.values().stream()
                .mapToInt(i -> i.effect().bonusArmor())
                .sum();
    }

    public int totalAttackStaminaCost() {
        return equipped.values().stream()
                .mapToInt(i -> Math.max(0, i.effect().staminaCost()))
                .sum();
    }
}
