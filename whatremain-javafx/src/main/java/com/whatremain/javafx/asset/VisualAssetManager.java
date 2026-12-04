package com.whatremain.javafx.asset;

import com.whatremain.kernel.event.GameEvent;
import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.FacingDirection;
import javafx.scene.image.Image;

/**
 * Presentation-layer contract resolving symbolic domain identifiers ({@code terrainId}, {@code archetypeId},
 * {@code itemId}) into JavaFX {@link SpriteFrame}s and reacting to {@link GameEvent}s for audio/visual cues.
 */
public interface VisualAssetManager {

    SpriteFrame resolveTerrainTile(String terrainId, int elevation, boolean blocksSight);

    SpriteFrame resolveWallBlock(String terrainId, int elevation);

    SpriteFrame resolveEntitySprite(
            String archetypeId,
            EntityKind kind,
            FacingDirection facing,
            ActionState actionState,
            long animationTick);

    Image resolveItemIcon(String itemId);

    Image resolveClassPortrait(String archetypeId);

    /**
     * Purges all loaded PNGs, sprite sheets, and procedural fallback caches so subsequent frames
     * reload modified files from {@code ./assets/} immediately at runtime (bound to {@code F5}).
     */
    void reloadAssets();

    default void clearCaches() {
        reloadAssets();
    }

    void onGameEvent(GameEvent event);
}
