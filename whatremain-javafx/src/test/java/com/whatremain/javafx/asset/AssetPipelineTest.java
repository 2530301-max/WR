package com.whatremain.javafx.asset;

import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.FacingDirection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssetPipelineTest {

    @Test
    void resolverHonorsExternalOverClasspathOverProceduralAndElevationVariants(@TempDir Path tempRoot)
            throws IOException {
        Path tilesDir = Files.createDirectories(tempRoot.resolve("tiles"));
        Path wallsDir = Files.createDirectories(tempRoot.resolve("walls"));
        Path iconsDir = Files.createDirectories(tempRoot.resolve("icons"));

        Map<String, URL> fakeClasspath = new HashMap<>();
        fakeClasspath.put("/assets/tiles/scorched_earth.png", URI.create("file:///cp/scorched_earth.png").toURL());
        fakeClasspath.put("/assets/icons/ration_pack.png", URI.create("file:///cp/ration_pack.png").toURL());

        AssetPathResolver resolver = new AssetPathResolver(List.of(tempRoot), fakeClasspath::get);

        // 1. Missing both on disk and classpath -> PROCEDURAL_FALLBACK
        ResolvedAssetSource wallFallback = resolver.resolveWallSource("ruined_wall", 2);
        assertEquals(ResolvedAssetSource.SourceKind.PROCEDURAL_FALLBACK, wallFallback.kind());

        // 2. Present on classpath only -> CLASSPATH_RESOURCE
        ResolvedAssetSource cpTile = resolver.resolveTerrainSource("scorched_earth", 0);
        assertEquals(ResolvedAssetSource.SourceKind.CLASSPATH_RESOURCE, cpTile.kind());
        assertEquals("/assets/tiles/scorched_earth.png", cpTile.classpathResource());

        // 3. Create external PNG -> EXTERNAL_FILE overrides classpath!
        Path extScorched = Files.write(tilesDir.resolve("scorched_earth.png"), new byte[]{1, 2, 3});
        ResolvedAssetSource extTile = resolver.resolveTerrainSource("scorched_earth", 0);
        assertEquals(ResolvedAssetSource.SourceKind.EXTERNAL_FILE, extTile.kind());
        assertEquals(extScorched.toAbsolutePath().normalize(), extTile.externalFile());

        // 4. Elevation-specific variant tiles/<id>_e2.png beats generic tiles/<id>.png at elevation 2
        Files.write(tilesDir.resolve("ancient_flagstone.png"), new byte[]{1});
        Path flagstoneE2 = Files.write(tilesDir.resolve("ancient_flagstone_e2.png"), new byte[]{2});

        ResolvedAssetSource atElev1 = resolver.resolveTerrainSource("ancient_flagstone", 1);
        assertEquals("tiles/ancient_flagstone.png", atElev1.matchedRelativePath());

        ResolvedAssetSource atElev2 = resolver.resolveTerrainSource("ancient_flagstone", 2);
        assertEquals("tiles/ancient_flagstone_e2.png", atElev2.matchedRelativePath());
        assertEquals(flagstoneE2.toAbsolutePath().normalize(), atElev2.externalFile());

        // 5. External wall and icon resolution
        Files.write(wallsDir.resolve("ruined_wall.png"), new byte[]{3});
        Files.write(iconsDir.resolve("stimpak_salve.png"), new byte[]{4});
        assertEquals(ResolvedAssetSource.SourceKind.EXTERNAL_FILE,
                resolver.resolveWallSource("ruined_wall", 2).kind());
        assertEquals(ResolvedAssetSource.SourceKind.EXTERNAL_FILE,
                resolver.resolveItemIconSource("stimpak_salve").kind());
    }

    @Test
    void entityResolutionPrioritizesSpriteSheetThenDirectionalPoseThenStaticPng(@TempDir Path tempRoot)
            throws IOException {
        Path entitiesDir = Files.createDirectories(tempRoot.resolve("entities"));
        AssetPathResolver resolver = new AssetPathResolver(List.of(tempRoot), p -> null);

        // Static PNG <id>.png
        Files.write(entitiesDir.resolve("wasteland_ghoul.png"), new byte[]{1});
        ResolvedAssetSource staticMatch = resolver.resolveEntitySource(
                "wasteland_ghoul", FacingDirection.SE, ActionState.MOVING, 1);
        assertEquals("entities/wasteland_ghoul.png", staticMatch.matchedRelativePath());
        assertFalse(staticMatch.spriteSheet());

        // Directional state PNG <id>_<state>_<facing>.png overrides static PNG
        Files.write(entitiesDir.resolve("wasteland_ghoul_moving_se.png"), new byte[]{2});
        ResolvedAssetSource poseMatch = resolver.resolveEntitySource(
                "wasteland_ghoul", FacingDirection.SE, ActionState.MOVING, 1);
        assertEquals("entities/wasteland_ghoul_moving_se.png", poseMatch.matchedRelativePath());
        assertFalse(poseMatch.spriteSheet());

        // 8-direction sprite sheet <id>_sheet.png takes highest priority
        Files.write(entitiesDir.resolve("wasteland_ghoul_sheet.png"), new byte[]{3});
        ResolvedAssetSource sheetMatch = resolver.resolveEntitySource(
                "wasteland_ghoul", FacingDirection.SE, ActionState.MOVING, 1);
        assertEquals("entities/wasteland_ghoul_sheet.png", sheetMatch.matchedRelativePath());
        assertTrue(sheetMatch.spriteSheet());
    }

    @Test
    void spriteSheetLayoutComputesExpectedRowsColumnsAndFootPivots() {
        // 384x512 sheet -> 8 columns of 48px, 8 rows of 64px
        SpriteSheetLayout.CellRegion cell = SpriteSheetLayout.computeCell(
                384, 512, FacingDirection.SE, ActionState.ATTACKING, 1);
        assertEquals(8, cell.totalCols());
        assertEquals(3, cell.row()); // N=0, NE=1, E=2, SE=3
        assertEquals(5, cell.col()); // ATTACKING phase 1 -> col 5
        assertEquals(5 * 48.0, cell.srcX(), 1e-6);
        assertEquals(3 * 64.0, cell.srcY(), 1e-6);
        assertEquals(48.0, cell.srcW(), 1e-6);
        assertEquals(64.0, cell.srcH(), 1e-6);
        assertEquals(24.0, cell.pivotX(), 1e-6);
        assertEquals(58.0, cell.pivotY(), 1e-6);

        // 240x512 sheet -> 5 compact state columns of 48px
        SpriteSheetLayout.CellRegion compact = SpriteSheetLayout.computeCell(
                240, 512, FacingDirection.NW, ActionState.DEAD, 0);
        assertEquals(5, compact.totalCols());
        assertEquals(7, compact.row());
        assertEquals(4, compact.col());
    }

    @Test
    void reloadAssetsIncrementsGenerationAndReflectsFilesystemChanges(@TempDir Path tempRoot)
            throws IOException {
        Path iconsDir = Files.createDirectories(tempRoot.resolve("icons"));
        VisualAssetCatalog catalog = new VisualAssetCatalog(tempRoot);
        assertEquals(0L, catalog.getReloadGeneration());
        assertEquals(ResolvedAssetSource.SourceKind.PROCEDURAL_FALLBACK,
                catalog.getPathResolver().resolveItemIconSource("relic_blade").kind());

        Files.write(iconsDir.resolve("relic_blade.png"), new byte[]{1, 2});
        catalog.reloadAssets();

        assertEquals(1L, catalog.getReloadGeneration());
        assertEquals(ResolvedAssetSource.SourceKind.EXTERNAL_FILE,
                catalog.getPathResolver().resolveItemIconSource("relic_blade").kind());
    }
}
