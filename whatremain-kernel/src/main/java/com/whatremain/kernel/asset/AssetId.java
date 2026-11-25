package com.whatremain.kernel.asset;

import java.util.Objects;

/**
 * Pure logical identifier for content or visual/audio assets (e.g. {@code terrain:scorched_stone}).
 * Never references file paths, URLs, or UI toolkit image/audio classes.
 */
public record AssetId(String namespace, String key) {

    public AssetId {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(key, "key");
        if (namespace.isBlank() || key.isBlank()) {
            throw new IllegalArgumentException("AssetId namespace and key must not be blank");
        }
    }

    public static AssetId of(String qualified) {
        Objects.requireNonNull(qualified, "qualified");
        int colon = qualified.indexOf(':');
        if (colon <= 0 || colon == qualified.length() - 1) {
            throw new IllegalArgumentException("Expected 'namespace:key' format, got: " + qualified);
        }
        return new AssetId(qualified.substring(0, colon), qualified.substring(colon + 1));
    }

    public String fullId() {
        return namespace + ":" + key;
    }

    @Override
    public String toString() {
        return fullId();
    }
}
