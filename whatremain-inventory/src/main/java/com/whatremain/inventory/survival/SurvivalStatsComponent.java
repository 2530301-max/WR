package com.whatremain.inventory.survival;

import com.whatremain.kernel.ecs.Component;

/**
 * Post-apocalyptic dark-fantasy survival and RPG progression attributes:
 * stamina, arcane/radiological corruption buildup, character level, and XP.
 */
public final class SurvivalStatsComponent implements Component {

    private int stamina;
    private final int maxStamina;
    private int corruption;
    private final int maxCorruption;
    private double corruptionFractionAccumulator;
    private int level;
    private int xp;

    public SurvivalStatsComponent(int maxStamina, int maxCorruption, int initialLevel) {
        if (maxStamina <= 0 || maxCorruption <= 0 || initialLevel < 1) {
            throw new IllegalArgumentException("Invalid survival stat bounds");
        }
        this.maxStamina = maxStamina;
        this.stamina = maxStamina;
        this.maxCorruption = maxCorruption;
        this.corruption = 0;
        this.level = initialLevel;
        this.xp = 0;
    }

    public int stamina() {
        return stamina;
    }

    public int maxStamina() {
        return maxStamina;
    }

    public void consumeStamina(int amount) {
        if (amount > 0) {
            stamina = Math.max(0, stamina - amount);
        }
    }

    public void restoreStamina(int amount) {
        if (amount > 0) {
            stamina = Math.min(maxStamina, stamina + amount);
        }
    }

    public int corruption() {
        return corruption;
    }

    public int maxCorruption() {
        return maxCorruption;
    }

    public int accumulateAmbientCorruption(double corruptionPerSecond, double deltaSeconds) {
        if (corruptionPerSecond <= 0.0 || deltaSeconds <= 0.0) {
            return 0;
        }
        corruptionFractionAccumulator += corruptionPerSecond * deltaSeconds;
        int wholePoints = (int) Math.floor(corruptionFractionAccumulator);
        if (wholePoints > 0) {
            corruptionFractionAccumulator -= wholePoints;
            return addCorruption(wholePoints);
        }
        return 0;
    }

    public int addCorruption(int amount) {
        if (amount <= 0) {
            return 0;
        }
        int before = corruption;
        corruption = Math.min(maxCorruption, corruption + amount);
        return corruption - before;
    }

    public int purgeCorruption(int amount) {
        if (amount <= 0) {
            return 0;
        }
        int before = corruption;
        corruption = Math.max(0, corruption - amount);
        return before - corruption;
    }

    public boolean isCriticallyCorrupted() {
        return corruption >= maxCorruption;
    }

    public int level() {
        return level;
    }

    public int xp() {
        return xp;
    }

    public int xpThresholdForNextLevel() {
        return level * 100;
    }

    /**
     * Grants XP and advances levels when crossing thresholds.
     *
     * @return number of levels gained
     */
    public int gainXp(int amount) {
        if (amount <= 0) {
            return 0;
        }
        xp += amount;
        int gainedLevels = 0;
        while (xp >= xpThresholdForNextLevel()) {
            xp -= xpThresholdForNextLevel();
            level++;
            gainedLevels++;
        }
        return gainedLevels;
    }

    public void restoreSavedState(int savedStamina, int savedCorruption, int savedLevel, int savedXp) {
        this.stamina = Math.max(0, Math.min(savedStamina, maxStamina));
        this.corruption = Math.max(0, Math.min(savedCorruption, maxCorruption));
        this.level = Math.max(1, savedLevel);
        this.xp = Math.max(0, savedXp);
        this.corruptionFractionAccumulator = 0.0;
    }
}
