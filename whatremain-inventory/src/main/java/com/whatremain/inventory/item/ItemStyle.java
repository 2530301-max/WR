package com.whatremain.inventory.item;

/**
 * Thematic and mechanical style of an item used to enforce class affinity rules
 * (for example, Mages may only equip or activate {@link #MAGICAL} items).
 */
public enum ItemStyle {
    UNIVERSAL,
    MAGICAL,
    HOLY_MARTIAL,
    STEALTH_AGILITY,
    SURVIVAL
}
