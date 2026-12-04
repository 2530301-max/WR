package com.whatremain.runtime.snapshot;

import java.util.List;

/**
 * Immutable read-model for the player's survival HUD, equipped gear, inventory bar, and active dialogue panel.
 */
public record PlayerHudView(
        long playerId,
        int hp,
        int maxHp,
        int stamina,
        int maxStamina,
        int corruption,
        int maxCorruption,
        int level,
        int xp,
        List<ItemSlotView> inventory,
        ActiveDialogueView activeDialogue,
        String className,
        List<EquippedItemView> equippedItems,
        int campaignLevel,
        int totalCampaignLevels,
        String levelTitle,
        int collectedGlyphs,
        int requiredGlyphs,
        int livingEnemies,
        boolean campaignCompleted,
        boolean playerBuried,
        double playerBuriedSecondsRemaining,
        String activeBossName,
        int activeBossHp,
        int activeBossMaxHp,
        int activeBossPhase,
        String activeBossAbilityBannerEs
) {
    public PlayerHudView {
        inventory = inventory == null ? List.of() : List.copyOf(inventory);
        className = className == null ? "Superviviente" : className;
        equippedItems = equippedItems == null ? List.of() : List.copyOf(equippedItems);
        campaignLevel = Math.max(1, campaignLevel);
        totalCampaignLevels = Math.max(1, totalCampaignLevels);
        levelTitle = levelTitle == null ? "Ruinas del Bastión" : levelTitle;
        playerBuriedSecondsRemaining = Math.max(0.0, playerBuriedSecondsRemaining);
        activeBossPhase = Math.max(0, activeBossPhase);
        activeBossAbilityBannerEs = activeBossAbilityBannerEs == null ? "" : activeBossAbilityBannerEs;
    }

    public PlayerHudView(
            long playerId,
            int hp,
            int maxHp,
            int stamina,
            int maxStamina,
            int corruption,
            int maxCorruption,
            int level,
            int xp,
            List<ItemSlotView> inventory,
            ActiveDialogueView activeDialogue,
            String className,
            List<EquippedItemView> equippedItems,
            int campaignLevel,
            int totalCampaignLevels,
            String levelTitle,
            int collectedGlyphs,
            int requiredGlyphs,
            int livingEnemies,
            boolean campaignCompleted
    ) {
        this(playerId, hp, maxHp, stamina, maxStamina, corruption, maxCorruption,
                level, xp, inventory, activeDialogue, className, equippedItems,
                campaignLevel, totalCampaignLevels, levelTitle, collectedGlyphs, requiredGlyphs,
                livingEnemies, campaignCompleted, false, 0.0, null, 0, 0, 0, "");
    }

    public PlayerHudView(
            long playerId,
            int hp,
            int maxHp,
            int stamina,
            int maxStamina,
            int corruption,
            int maxCorruption,
            int level,
            int xp,
            List<ItemSlotView> inventory,
            ActiveDialogueView activeDialogue,
            String className,
            List<EquippedItemView> equippedItems
    ) {
        this(playerId, hp, maxHp, stamina, maxStamina, corruption, maxCorruption,
                level, xp, inventory, activeDialogue, className, equippedItems,
                1, 1, "Ruinas del Bastión Ceniza", 0, 0, 0, false);
    }

    public PlayerHudView(
            long playerId,
            int hp,
            int maxHp,
            int stamina,
            int maxStamina,
            int corruption,
            int maxCorruption,
            int level,
            int xp,
            List<ItemSlotView> inventory,
            ActiveDialogueView activeDialogue
    ) {
        this(playerId, hp, maxHp, stamina, maxStamina, corruption, maxCorruption,
                level, xp, inventory, activeDialogue, "Superviviente", List.of());
    }
}
