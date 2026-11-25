package com.whatremain.combat.component;

import com.whatremain.kernel.ecs.Component;

/**
 * Hit points and life state of a damageable entity.
 */
public final class HealthComponent implements Component {

    private int hp;
    private int maxHp;
    private final int xpReward;

    public HealthComponent(int hp, int maxHp, int xpReward) {
        if (maxHp <= 0) {
            throw new IllegalArgumentException("maxHp must be positive");
        }
        this.maxHp = maxHp;
        this.hp = Math.max(0, Math.min(hp, maxHp));
        this.xpReward = Math.max(0, xpReward);
    }

    public int hp() {
        return hp;
    }

    public int maxHp() {
        return maxHp;
    }

    public int xpReward() {
        return xpReward;
    }

    public boolean alive() {
        return hp > 0;
    }

    public void damage(int amount) {
        if (amount > 0) {
            hp = Math.max(0, hp - amount);
        }
    }

    public void heal(int amount) {
        if (amount > 0 && alive()) {
            hp = Math.min(maxHp, hp + amount);
        }
    }

    public void increaseMaxHp(int bonusHp) {
        if (bonusHp > 0) {
            maxHp += bonusHp;
            hp += bonusHp;
        }
    }
}
