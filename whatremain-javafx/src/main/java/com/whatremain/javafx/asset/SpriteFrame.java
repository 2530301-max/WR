package com.whatremain.javafx.asset;

import javafx.scene.image.Image;

import java.util.Objects;

/**
 * Region within a sprite sheet or procedural texture along with its foot/ground anchor pivot.
 *
 * @param atlasImage backing JavaFX image
 * @param srcX       source X in pixels
 * @param srcY       source Y in pixels
 * @param srcW       source width in pixels
 * @param srcH       source height in pixels
 * @param pivotX     horizontal anchor offset from srcX (projected onto world point X)
 * @param pivotY     vertical anchor offset from srcY (projected onto world point Y at feet/base)
 */
public record SpriteFrame(
        Image atlasImage,
        double srcX,
        double srcY,
        double srcW,
        double srcH,
        double pivotX,
        double pivotY
) {
    public SpriteFrame {
        Objects.requireNonNull(atlasImage, "atlasImage");
    }
}
