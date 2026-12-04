package com.whatremain.javafx.asset;

import java.nio.file.Path;

/**
 * Pure-Java descriptor of where a visual asset was resolved from (external filesystem,
 * packaged classpath resource, or in-memory procedural fallback).
 *
 * <p>Free of {@code javafx.*} imports so asset lookup priority is 100% unit-testable headlessly.
 */
public record ResolvedAssetSource(
        SourceKind kind,
        String matchedRelativePath,
        Path externalFile,
        String classpathResource,
        boolean spriteSheet
) {

    public enum SourceKind {
        EXTERNAL_FILE,
        CLASSPATH_RESOURCE,
        PROCEDURAL_FALLBACK
    }

    public static ResolvedAssetSource external(String relPath, Path file, boolean spriteSheet) {
        return new ResolvedAssetSource(SourceKind.EXTERNAL_FILE, relPath, file, null, spriteSheet);
    }

    public static ResolvedAssetSource classpath(String relPath, String resourcePath, boolean spriteSheet) {
        return new ResolvedAssetSource(SourceKind.CLASSPATH_RESOURCE, relPath, null, resourcePath, spriteSheet);
    }

    public static ResolvedAssetSource procedural() {
        return new ResolvedAssetSource(SourceKind.PROCEDURAL_FALLBACK, null, null, null, false);
    }
}
