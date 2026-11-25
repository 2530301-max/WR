package com.whatremain.inventory.item;

/**
 * Logical effects applied when consuming or equipping an item.
 */
public record ItemEffect(
        int healHp,
        int restoreStamina,
        int purgeCorruption,
        int bonusAttack,
        int bonusArmor
) {
    public static ItemEffect none() {
        return new ItemEffect(0, 0, 0, 0, 0);
    }

    public static ItemEffect consumable(int healHp, int restoreStamina, int purgeCorruption) {
        return new ItemEffect(healHp, restoreStamina, purgeCorruption, 0, 0);
    }

    public static ItemEffect equipment(int bonusAttack, int bonusArmor) {
        return new ItemEffect(0, 0, 0, bonusAttack, bonusArmor);
    }
}
