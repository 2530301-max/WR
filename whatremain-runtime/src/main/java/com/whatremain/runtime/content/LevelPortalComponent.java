package com.whatremain.runtime.content;

import com.whatremain.kernel.ecs.Component;

/**
 * Interactive runic portal or victory altar connecting campaign levels 1 through 5.
 */
public final class LevelPortalComponent implements Component {

    private final int targetLevel;
    private final int requiredGlyphs;
    private final boolean requiresBossDefeat;
    private final boolean finalVictoryAltar;

    public LevelPortalComponent(
            int targetLevel,
            int requiredGlyphs,
            boolean requiresBossDefeat,
            boolean finalVictoryAltar) {
        this.targetLevel = targetLevel;
        this.requiredGlyphs = Math.max(0, requiredGlyphs);
        this.requiresBossDefeat = requiresBossDefeat;
        this.finalVictoryAltar = finalVictoryAltar;
    }

    public int targetLevel() {
        return targetLevel;
    }

    public int requiredGlyphs() {
        return requiredGlyphs;
    }

    public boolean requiresBossDefeat() {
        return requiresBossDefeat;
    }

    public boolean finalVictoryAltar() {
        return finalVictoryAltar;
    }
}
