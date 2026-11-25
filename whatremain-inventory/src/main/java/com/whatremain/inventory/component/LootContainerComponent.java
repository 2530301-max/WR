package com.whatremain.inventory.component;

import com.whatremain.inventory.item.ItemStack;
import com.whatremain.kernel.ecs.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Attachable to wasteland caches, corpses, or chests containing lootable {@link ItemStack}s.
 */
public final class LootContainerComponent implements Component {

    private final List<ItemStack> items = new ArrayList<>();
    private boolean opened;

    public LootContainerComponent(List<ItemStack> initialItems) {
        if (initialItems != null) {
            items.addAll(initialItems);
        }
    }

    public List<ItemStack> contents() {
        return Collections.unmodifiableList(items);
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public boolean opened() {
        return opened;
    }

    public List<ItemStack> takeAll() {
        opened = true;
        List<ItemStack> taken = List.copyOf(items);
        items.clear();
        return taken;
    }

    public void putRemaining(List<ItemStack> leftover) {
        items.clear();
        items.addAll(leftover);
    }
}
