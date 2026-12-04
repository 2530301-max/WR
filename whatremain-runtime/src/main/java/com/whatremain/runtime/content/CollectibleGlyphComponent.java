package com.whatremain.runtime.content;

import com.whatremain.kernel.ecs.Component;

/**
 * Collectible runic glyph required to unseal level portals while rewarding XP and vigor.
 */
public final class CollectibleGlyphComponent implements Component {

    private final int xpReward;
    private final int staminaBonus;
    private boolean collected;

    public CollectibleGlyphComponent(int xpReward, int staminaBonus) {
        this.xpReward = Math.max(0, xpReward);
        this.staminaBonus = Math.max(0, staminaBonus);
    }

    public int xpReward() {
        return xpReward;
    }

    public int staminaBonus() {
        return staminaBonus;
    }

    public boolean collected() {
        return collected;
    }

    public void markCollected() {
        this.collected = true;
    }
}
