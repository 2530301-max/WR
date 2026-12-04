package com.whatremain.inventory.item;

/**
 * Logical effects applied when consuming, activating, or equipping an item.
 */
public record ItemEffect(
        int healHp,
        int restoreStamina,
        int purgeCorruption,
        int bonusAttack,
        int bonusArmor,
        int staminaCost,
        int areaArcaneDamage,
        double areaRadius
) {
    public ItemEffect(
            int healHp,
            int restoreStamina,
            int purgeCorruption,
            int bonusAttack,
            int bonusArmor
    ) {
        this(healHp, restoreStamina, purgeCorruption, bonusAttack, bonusArmor, 0, 0, 0.0);
    }

    public static ItemEffect none() {
        return new ItemEffect(0, 0, 0, 0, 0, 0, 0, 0.0);
    }

    public static ItemEffect consumable(int healHp, int restoreStamina, int purgeCorruption) {
        return new ItemEffect(healHp, restoreStamina, purgeCorruption, 0, 0, 0, 0, 0.0);
    }

    public static ItemEffect equipment(int bonusAttack, int bonusArmor) {
        return new ItemEffect(0, 0, 0, bonusAttack, bonusArmor, 0, 0, 0.0);
    }

    public static ItemEffect equipment(int bonusAttack, int bonusArmor, int attackStaminaCost) {
        return new ItemEffect(0, 0, 0, bonusAttack, bonusArmor, Math.max(0, attackStaminaCost), 0, 0.0);
    }

    public static ItemEffect vigorPoweredConsumable(
            int staminaCost,
            int healHp,
            int purgeCorruption,
            int areaArcaneDamage,
            double areaRadius
    ) {
        return new ItemEffect(
                healHp,
                0,
                purgeCorruption,
                0,
                0,
                Math.max(0, staminaCost),
                Math.max(0, areaArcaneDamage),
                Math.max(0.0, areaRadius)
        );
    }
}
