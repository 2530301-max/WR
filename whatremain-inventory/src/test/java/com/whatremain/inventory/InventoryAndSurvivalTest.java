package com.whatremain.inventory;

import com.whatremain.inventory.component.EquipmentComponent;
import com.whatremain.inventory.component.InventoryComponent;
import com.whatremain.inventory.item.EquipmentSlot;
import com.whatremain.inventory.item.ItemCategory;
import com.whatremain.inventory.item.ItemDefinition;
import com.whatremain.inventory.item.ItemEffect;
import com.whatremain.inventory.survival.SurvivalStatsComponent;
import com.whatremain.kernel.asset.AssetId;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

public class InventoryAndSurvivalTest {

    private static final ItemDefinition SALVE = new ItemDefinition(
            "salve", "Salve", ItemCategory.CONSUMABLE, AssetId.of("item:salve"),
            0.5, 3, Optional.empty(), ItemEffect.consumable(25, 0, 15));

    private static final ItemDefinition HEAVY_PLATE = new ItemDefinition(
            "plate", "Heavy Plate", ItemCategory.ARMOR, AssetId.of("item:plate"),
            18.0, 1, Optional.of(EquipmentSlot.BODY_ARMOR), ItemEffect.equipment(0, 8));

    @Test
    public void inventoryMergesStacksEnforcesCapacityAndTracksEncumbrance() {
        InventoryComponent inv = new InventoryComponent(3, 15.0);

        assertEquals(0, inv.addItem(SALVE, 4)); // Slot 0 -> 3, Slot 1 -> 1
        assertEquals(3, inv.slot(0).orElseThrow().quantity());
        assertEquals(1, inv.slot(1).orElseThrow().quantity());
        assertFalse(inv.isEncumbered());

        assertEquals(0, inv.addItem(HEAVY_PLATE, 1)); // Slot 2 -> 1 (weight 2.0 + 18.0 = 20.0 > 15.0)
        assertTrue(inv.isEncumbered());

        // Inventory now has 0 empty slots for non-stackable plate
        assertEquals(1, inv.addItem(HEAVY_PLATE, 1));
    }

    @Test
    public void equipmentSwapsGearAndSumsModifiers() {
        EquipmentComponent eq = new EquipmentComponent();
        assertTrue(eq.equip(HEAVY_PLATE).isEmpty());
        assertEquals(8, eq.totalBonusArmor());

        ItemDefinition lightCoat = new ItemDefinition(
                "coat", "Coat", ItemCategory.ARMOR, AssetId.of("item:coat"),
                3.0, 1, Optional.of(EquipmentSlot.BODY_ARMOR), ItemEffect.equipment(0, 3));
        Optional<ItemDefinition> replaced = eq.equip(lightCoat);
        assertEquals(Optional.of(HEAVY_PLATE), replaced);
        assertEquals(3, eq.totalBonusArmor());
    }

    @Test
    public void survivalStatsAccumulateCorruptionAndAdvanceLevels() {
        SurvivalStatsComponent survival = new SurvivalStatsComponent(100, 100, 1);

        assertEquals(0, survival.accumulateAmbientCorruption(4.0, 0.20)); // 0.8 fractional
        assertEquals(1, survival.accumulateAmbientCorruption(4.0, 0.10)); // 1.2 -> +1 integer point
        assertEquals(1, survival.corruption());

        survival.addCorruption(50);
        assertEquals(20, survival.purgeCorruption(20));
        assertEquals(31, survival.corruption());

        // Level 1 needs 100 XP; Level 2 needs 200 XP -> 320 XP reaches Level 3 with 20 XP remainder
        int gained = survival.gainXp(320);
        assertEquals(2, gained);
        assertEquals(3, survival.level());
        assertEquals(20, survival.xp());
    }
}
