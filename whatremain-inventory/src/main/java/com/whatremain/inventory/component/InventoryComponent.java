package com.whatremain.inventory.component;

import com.whatremain.inventory.item.ItemDefinition;
import com.whatremain.inventory.item.ItemStack;
import com.whatremain.kernel.ecs.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Slot-indexed inventory with stacking and Fallout-style carry weight limits.
 */
public final class InventoryComponent implements Component {

    private final int capacitySlots;
    private final double maxCarryWeight;
    private final List<ItemStack> slots;

    public InventoryComponent(int capacitySlots, double maxCarryWeight) {
        if (capacitySlots <= 0) {
            throw new IllegalArgumentException("capacitySlots must be positive");
        }
        if (maxCarryWeight <= 0.0) {
            throw new IllegalArgumentException("maxCarryWeight must be positive");
        }
        this.capacitySlots = capacitySlots;
        this.maxCarryWeight = maxCarryWeight;
        this.slots = new ArrayList<>(Collections.nCopies(capacitySlots, null));
    }

    public int capacitySlots() {
        return capacitySlots;
    }

    public double maxCarryWeight() {
        return maxCarryWeight;
    }

    public Optional<ItemStack> slot(int index) {
        checkSlotIndex(index);
        return Optional.ofNullable(slots.get(index));
    }

    public List<Optional<ItemStack>> allSlots() {
        List<Optional<ItemStack>> view = new ArrayList<>(capacitySlots);
        for (ItemStack stack : slots) {
            view.add(Optional.ofNullable(stack));
        }
        return Collections.unmodifiableList(view);
    }

    /**
     * Adds up to {@code quantity} items, merging into existing partial stacks first and then empty slots.
     *
     * @return leftover quantity that could not fit due to full slots.
     */
    public int addItem(ItemDefinition item, int quantity) {
        Objects.requireNonNull(item, "item");
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        int remaining = quantity;

        // First pass: merge into partial stacks
        for (int i = 0; i < capacitySlots && remaining > 0; i++) {
            ItemStack existing = slots.get(i);
            if (existing != null && existing.item().id().equals(item.id()) && existing.quantity() < item.maxStack()) {
                int space = item.maxStack() - existing.quantity();
                int toAdd = Math.min(space, remaining);
                slots.set(i, new ItemStack(item, existing.quantity() + toAdd));
                remaining -= toAdd;
            }
        }

        // Second pass: populate empty slots
        for (int i = 0; i < capacitySlots && remaining > 0; i++) {
            if (slots.get(i) == null) {
                int toAdd = Math.min(item.maxStack(), remaining);
                slots.set(i, new ItemStack(item, toAdd));
                remaining -= toAdd;
            }
        }
        return remaining;
    }

    public Optional<ItemDefinition> removeOneFromSlot(int slotIndex) {
        checkSlotIndex(slotIndex);
        ItemStack stack = slots.get(slotIndex);
        if (stack == null) {
            return Optional.empty();
        }
        if (stack.quantity() == 1) {
            slots.set(slotIndex, null);
        } else {
            slots.set(slotIndex, new ItemStack(stack.item(), stack.quantity() - 1));
        }
        return Optional.of(stack.item());
    }

    public boolean hasItem(String itemId, int minQuantity) {
        return countItem(itemId) >= minQuantity;
    }

    public int countItem(String itemId) {
        int total = 0;
        for (ItemStack stack : slots) {
            if (stack != null && stack.item().id().equals(itemId)) {
                total += stack.quantity();
            }
        }
        return total;
    }

    public boolean removeById(String itemId, int quantity) {
        if (!hasItem(itemId, quantity)) {
            return false;
        }
        int remaining = quantity;
        for (int i = 0; i < capacitySlots && remaining > 0; i++) {
            ItemStack stack = slots.get(i);
            if (stack != null && stack.item().id().equals(itemId)) {
                int take = Math.min(remaining, stack.quantity());
                if (take == stack.quantity()) {
                    slots.set(i, null);
                } else {
                    slots.set(i, new ItemStack(stack.item(), stack.quantity() - take));
                }
                remaining -= take;
            }
        }
        return true;
    }

    public double totalWeight() {
        double weight = 0.0;
        for (ItemStack stack : slots) {
            if (stack != null) {
                weight += stack.totalWeight();
            }
        }
        return weight;
    }

    public boolean isEncumbered() {
        return totalWeight() > maxCarryWeight;
    }

    private void checkSlotIndex(int index) {
        if (index < 0 || index >= capacitySlots) {
            throw new IndexOutOfBoundsException("Invalid inventory slot index: " + index);
        }
    }
}
