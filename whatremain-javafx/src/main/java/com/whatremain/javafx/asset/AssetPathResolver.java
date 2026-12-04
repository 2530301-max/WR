package com.whatremain.javafx.asset;

import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.FacingDirection;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/**
 * Pure-Java asset locator implementing the 3-tier lookup hierarchy for <b>WhatRemain</b>:
 * <ol>
 *   <li>External editable {@code assets/} folder on disk (configured via {@code -Dwhatremain.assets.dir},
 *       {@code ./assets}, or {@code ../assets})</li>
 *   <li>Packaged classpath resource under {@code /assets/...}</li>
 *   <li>In-memory procedural generator fallback</li>
 * </ol>
 *
 * <p>Contains zero {@code javafx.*} dependencies so filesystem and classpath priority rules can be
 * verified deterministically in headless JUnit 5 tests.
 */
public final class AssetPathResolver {

    public static final String ASSETS_DIR_PROPERTY = "whatremain.assets.dir";

    private final List<Path> externalRoots;
    private final Function<String, URL> classpathLookup;

    public AssetPathResolver() {
        this(defaultExternalRoots(), path -> AssetPathResolver.class.getResource(path));
    }

    public AssetPathResolver(List<Path> externalRoots, Function<String, URL> classpathLookup) {
        this.externalRoots = List.copyOf(Objects.requireNonNull(externalRoots, "externalRoots"));
        this.classpathLookup = Objects.requireNonNull(classpathLookup, "classpathLookup");
    }

    public static List<Path> defaultExternalRoots() {
        List<Path> roots = new ArrayList<>(3);
        String configured = System.getProperty(ASSETS_DIR_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            roots.add(Path.of(configured.trim()));
        }
        roots.add(Path.of("assets"));
        roots.add(Path.of("..", "assets"));
        return roots;
    }

    public List<Path> getExternalRoots() {
        return externalRoots;
    }

    public ResolvedAssetSource resolveTerrainSource(String terrainId, int elevation) {
        String id = sanitizeId(terrainId, "scorched_earth");
        int clampedElev = Math.max(0, elevation);
        List<Candidate> candidates = List.of(
                new Candidate("tiles/" + id + "_e" + clampedElev + ".png", false),
                new Candidate("tiles/" + id + ".png", false)
        );
        return locateFirstAvailable(candidates);
    }

    public ResolvedAssetSource resolveWallSource(String terrainId, int elevation) {
        String id = sanitizeId(terrainId, "ruined_wall");
        int clampedElev = Math.max(0, elevation);
        List<Candidate> candidates = List.of(
                new Candidate("walls/" + id + "_e" + clampedElev + ".png", false),
                new Candidate("walls/" + id + ".png", false)
        );
        return locateFirstAvailable(candidates);
    }

    public ResolvedAssetSource resolveEntitySource(
            String archetypeId,
            FacingDirection facing,
            ActionState actionState,
            int animPhase) {
        String id = sanitizeId(archetypeId, "prop");
        String dir = (facing != null ? facing : FacingDirection.S).name().toLowerCase(Locale.ROOT);
        String state = (actionState != null ? actionState : ActionState.IDLE).name().toLowerCase(Locale.ROOT);
        int phase = Math.max(0, animPhase) % 2;

        List<Candidate> candidates = List.of(
                new Candidate("entities/" + id + "_sheet.png", true),
                new Candidate("entities/" + id + "_" + state + "_" + dir + "_" + phase + ".png", false),
                new Candidate("entities/" + id + "_" + state + "_" + dir + ".png", false),
                new Candidate("entities/" + id + "_" + state + ".png", false),
                new Candidate("entities/" + id + ".png", false)
        );
        return locateFirstAvailable(candidates);
    }

    public ResolvedAssetSource resolveItemIconSource(String itemId) {
        String id = sanitizeId(itemId, "salvage");
        List<Candidate> candidates = List.of(
                new Candidate("icons/" + id + ".png", false)
        );
        return locateFirstAvailable(candidates);
    }

    public ResolvedAssetSource resolvePortraitSource(String archetypeId) {
        String id = sanitizeId(archetypeId, "survivor_wanderer");
        List<Candidate> candidates = List.of(
                new Candidate("portraits/" + id + ".png", false)
        );
        return locateFirstAvailable(candidates);
    }

    private ResolvedAssetSource locateFirstAvailable(List<Candidate> candidates) {
        // Tier 1: External filesystem roots (user/modder overrides always win over packaged resources)
        for (Path root : externalRoots) {
            for (Candidate candidate : candidates) {
                Path file = root.resolve(candidate.relativePath());
                if (Files.isRegularFile(file) && Files.isReadable(file)) {
                    return ResolvedAssetSource.external(
                            candidate.relativePath(), file.toAbsolutePath().normalize(), candidate.spriteSheet());
                }
            }
        }

        // Tier 2: Classpath resources (/assets/...)
        for (Candidate candidate : candidates) {
            String resourcePath = "/assets/" + candidate.relativePath();
            if (classpathLookup.apply(resourcePath) != null) {
                return ResolvedAssetSource.classpath(
                        candidate.relativePath(), resourcePath, candidate.spriteSheet());
            }
        }

        // Tier 3: Procedural in-memory synthesis
        return ResolvedAssetSource.procedural();
    }

    private static String sanitizeId(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        int colonIdx = normalized.indexOf(':');
        if (colonIdx >= 0 && colonIdx + 1 < normalized.length()) {
            normalized = normalized.substring(colonIdx + 1);
        }
        return normalized.replaceAll("[^a-z0-9_\\-]", "_");
    }

    private record Candidate(String relativePath, boolean spriteSheet) {
    }
}
