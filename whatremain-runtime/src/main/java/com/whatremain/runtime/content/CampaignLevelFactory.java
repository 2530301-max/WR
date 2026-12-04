package com.whatremain.runtime.content;

import com.whatremain.combat.component.AiBehaviorComponent;
import com.whatremain.combat.component.CombatActionComponent;
import com.whatremain.combat.component.CombatStatsComponent;
import com.whatremain.combat.component.HealthComponent;
import com.whatremain.combat.damage.DamageType;
import com.whatremain.combat.damage.ResistanceProfile;
import com.whatremain.dialogue.component.ActiveDialogueComponent;
import com.whatremain.dialogue.component.DialogueSpeakerComponent;
import com.whatremain.inventory.component.EquipmentComponent;
import com.whatremain.inventory.component.InventoryComponent;
import com.whatremain.inventory.component.LootContainerComponent;
import com.whatremain.inventory.item.ItemStack;
import com.whatremain.inventory.survival.SurvivalStatsComponent;
import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.ecs.EntityWorld;
import com.whatremain.runtime.CharacterClassCatalog;
import com.whatremain.runtime.CharacterClassCatalog.ClassSpecification;
import com.whatremain.runtime.CharacterClassId;
import com.whatremain.runtime.content.InteractiveShrineComponent.BlessingKind;
import com.whatremain.world.component.IdentityComponent;
import com.whatremain.world.component.LogicalRole;
import com.whatremain.world.component.NavigationComponent;
import com.whatremain.world.component.TransformComponent;
import com.whatremain.world.coord.CompassDirection;
import com.whatremain.world.coord.GridCoord;
import com.whatremain.world.map.IsometricMap;
import com.whatremain.world.map.TerrainDefinition;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Builds the 5-level expanded ARPG campaign for <b>WhatRemain</b>, scaling map dimensions from
 * {@code 28x28} up to {@code 44x44} with progressive enemy archetypes, collectible glyphs,
 * power-up shrines, class-tailored loot caches, and runic level transition portals.
 */
public final class CampaignLevelFactory {

    public static final int TOTAL_CAMPAIGN_LEVELS = 5;
    public static final String BOSS_ARCHETYPE_ID = "archon_malakor";
    public static final String HEREBOS_ARCHETYPE_ID = "herebos_fiel";
    public static final String HEREBOS_EXIT_ARCHETYPE_ID = "herebos_exit_portal";

    private CampaignLevelFactory() {
    }

    public record LevelSetup(
            int levelNumber,
            String levelTitle,
            int requiredGlyphs,
            IsometricMap map,
            EntityWorld world,
            EntityId playerId
    ) {
    }

    /**
     * Preserved player state transferred seamlessly when crossing a {@link LevelPortalComponent}.
     */
    public record CarriedPlayerState(
            HealthComponent health,
            CombatStatsComponent combatStats,
            SurvivalStatsComponent survival,
            InventoryComponent inventory,
            EquipmentComponent equipment,
            ActiveDialogueComponent dialogue
    ) {
    }

    public static LevelSetup buildLevel(
            CoreContentCatalog catalog,
            CharacterClassId classId,
            int levelNumber,
            CarriedPlayerState carriedState) {
        Objects.requireNonNull(catalog, "catalog");
        Objects.requireNonNull(classId, "classId");
        int clampedLevel = Math.max(1, Math.min(TOTAL_CAMPAIGN_LEVELS, levelNumber));
        return switch (clampedLevel) {
            case 1 -> buildLevel1UmbralCeniza(catalog, classId, carriedState);
            case 2 -> buildLevel2AcueductosEscoria(catalog, classId, carriedState);
            case 3 -> buildLevel3ClaustroSellos(catalog, classId, carriedState);
            case 4 -> buildLevel4ForjaCrater(catalog, classId, carriedState);
            default -> buildLevel5CiudadelaReyCeniza(catalog, classId, carriedState);
        };
    }

    // =========================================================================
    // NIVEL 1 — Umbral de Ceniza (28 x 28 = 784 casillas, ~8 enemigos)
    // =========================================================================
    private static LevelSetup buildLevel1UmbralCeniza(
            CoreContentCatalog catalog, CharacterClassId classId, CarriedPlayerState carried) {
        TerrainSet t = TerrainSet.from(catalog);
        IsometricMap map = new IsometricMap(28, 28, t.scorched);

        // Carretera principal quebrada de Oeste a Este y ramal Sur hacia el santuario
        fillRect(map, 1, 4, 22, 5, 0, t.asphalt);
        fillRect(map, 8, 5, 9, 20, 0, t.asphalt);
        fillRect(map, 9, 19, 21, 20, 0, t.asphalt);

        // Muros derruidos y coberturas de visión (cota 2)
        placeWalls(map, t.wall, new int[][]{
                {7, 1}, {7, 2}, {7, 3},
                {4, 8}, {5, 8}, {6, 8},
                {10, 4}, {11, 4}, {12, 4},
                {15, 7}, {15, 8}, {15, 9},
                {6, 15}, {7, 15}, {12, 15}, {13, 15},
                {19, 11}, {19, 12}, {19, 13}
        });

        // Escombros y grietas irradiadas
        fillRect(map, 2, 9, 3, 9, 1, t.rubble);
        fillRect(map, 5, 12, 6, 13, 0, t.chasm);
        fillRect(map, 17, 16, 18, 17, 0, t.chasm);

        // Focos de ciénaga arcana
        fillRect(map, 6, 6, 7, 6, 0, t.mire);
        map.setTile(6, 7, 0, t.mire);
        fillRect(map, 14, 18, 16, 18, 0, t.mire);

        // Cuartel oriental elevado (cota 1) + terraza antigua intermedia (10..14, 9..14)
        fillRect(map, 10, 9, 14, 14, 1, t.flagstone);
        map.setTile(10, 9, 1, t.ramp);
        map.setTile(10, 10, 1, t.ramp);
        fillRect(map, 12, 11, 14, 14, 2, t.flagstone);
        fillRect(map, 11, 11, 11, 12, 1, t.ramp);
        fillRect(map, 12, 11, 12, 12, 2, t.ramp);

        fillRect(map, 20, 3, 25, 8, 1, t.flagstone);
        map.setTile(20, 4, 1, t.ramp);
        map.setTile(20, 5, 1, t.ramp);

        // Santuario del Portal Sureste (cota 1 -> cota 2) con rampa amplia de 3 casillas
        fillRect(map, 20, 20, 26, 26, 1, t.flagstone);
        fillRect(map, 20, 20, 22, 20, 1, t.ramp);
        fillRect(map, 23, 23, 26, 26, 2, t.flagstone);
        fillRect(map, 22, 23, 22, 25, 1, t.ramp);
        fillRect(map, 23, 23, 23, 25, 2, t.ramp);

        EntityWorld world = new EntityWorld();
        EntityId playerId = spawnPlayer(world, map, classId, new GridCoord(2, 3), carried, catalog, t.scorched);

        // NPC Cronista Vael
        spawnChronicler(world, map, new GridCoord(5, 3), t.scorched);

        // Contenedores de botín (3)
        spawnLoot(world, map, "loot_supply_crate", "Caja de Suministros", new GridCoord(3, 6), List.of(
                new ItemStack(catalog.items().getOrThrow("relic_blade"), 1),
                new ItemStack(catalog.items().getOrThrow("stimpak_salve"), 1)
        ), t.scorched);
        spawnLoot(world, map, "loot_reliquary", "Relicario del Bastión", new GridCoord(13, 13), List.of(
                new ItemStack(catalog.items().getOrThrow("ancient_relic_shard"), 1),
                new ItemStack(catalog.items().getOrThrow("warden_coat"), 1),
                new ItemStack(catalog.items().getOrThrow("mage_void_focus"), 1),
                new ItemStack(catalog.items().getOrThrow("paladin_relic_halberd"), 1),
                new ItemStack(catalog.items().getOrThrow("rogue_nightfang_blade"), 1)
        ), t.flagstone);
        spawnLoot(world, map, "loot_supply_crate", "Alijo del Cuartel", new GridCoord(23, 5),
                classSupplyPack(catalog, classId, 1), t.flagstone);

        // Coleccionables (2 Glifos Rúnicos; 1 requerido) y 1 Altar de Vitalidad
        spawnGlyph(world, map, new GridCoord(22, 6), 40, 20, t.flagstone);
        spawnGlyph(world, map, new GridCoord(11, 21), 40, 20, t.scorched);
        spawnShrine(world, map, "shrine_vitality", "Altar de Vitalidad Ceniza",
                new GridCoord(16, 4), BlessingKind.VITALITY, 20, t.scorched);

        // Portal Rúnico al Nivel 2
        spawnPortal(world, map, new GridCoord(25, 25), 2, 1, false, false, t.flagstone);

        // Enemigos (~8: 4 Necrófagos, 3 Saqueadores, 1 Acechador Arcano)
        spawnGhoul(world, map, new GridCoord(9, 6), 1.0, t.asphalt);
        spawnGhoul(world, map, new GridCoord(17, 5), 1.0, t.asphalt);
        spawnGhoul(world, map, new GridCoord(9, 15), 1.0, t.asphalt);
        spawnGhoul(world, map, new GridCoord(18, 20), 1.0, t.asphalt);
        spawnRaider(world, map, new GridCoord(11, 10), 1.0, t.flagstone);
        spawnRaider(world, map, new GridCoord(22, 7), 1.0, t.flagstone);
        spawnRaider(world, map, new GridCoord(21, 22), 1.0, t.flagstone);
        spawnStalker(world, map, new GridCoord(24, 24), 1.0, t.flagstone);

        // Props atmosféricos
        spawnProp(world, map, "prop_brazier", "Brasero Rúnico", new GridCoord(5, 2));
        spawnProp(world, map, "prop_obelisk", "Obelisco Fracturado", new GridCoord(13, 11));
        spawnProp(world, map, "prop_brazier", "Brasero del Portal", new GridCoord(24, 25));

        return new LevelSetup(1, "Nivel 1 — Umbral de Ceniza", 1, map, world, playerId);
    }

    // =========================================================================
    // NIVEL 2 — Acueductos de Escoria (32 x 32 = 1,024 casillas, ~12 enemigos)
    // =========================================================================
    private static LevelSetup buildLevel2AcueductosEscoria(
            CoreContentCatalog catalog, CharacterClassId classId, CarriedPlayerState carried) {
        TerrainSet t = TerrainSet.from(catalog);
        IsometricMap map = new IsometricMap(32, 32, t.scorched);

        // Tres canales norte-sur de ciénaga y abismo
        fillRect(map, 9, 2, 10, 29, 0, t.mire);
        fillRect(map, 18, 2, 19, 29, 0, t.mire);
        fillRect(map, 9, 13, 10, 17, 0, t.chasm);
        fillRect(map, 18, 8, 19, 11, 0, t.chasm);
        fillRect(map, 18, 20, 19, 23, 0, t.chasm);

        // Puentes elevados de piedra antigua (cota 1) con rampas de acceso
        buildBridgeEastWest(map, t, 7, 12, 6, 7);
        buildBridgeEastWest(map, t, 7, 12, 23, 24);
        buildBridgeEastWest(map, t, 16, 21, 5, 6);
        buildBridgeEastWest(map, t, 16, 21, 15, 16);
        buildBridgeEastWest(map, t, 16, 21, 25, 26);

        // Calzadas conectoras y esclusas amuralladas
        fillRect(map, 2, 6, 7, 7, 0, t.asphalt);
        fillRect(map, 12, 6, 16, 25, 0, t.asphalt);
        fillRect(map, 21, 15, 26, 27, 0, t.asphalt);

        placeWalls(map, t.wall, new int[][]{
                {6, 10}, {6, 11}, {6, 12},
                {14, 10}, {15, 10}, {14, 20}, {15, 20},
                {23, 9}, {23, 10}, {23, 11}, {23, 19}, {23, 20}
        });

        // Cámara oriental de bombeo (cota 1 -> cota 2) con rampa doble
        fillRect(map, 25, 23, 30, 30, 1, t.flagstone);
        map.setTile(25, 25, 1, t.ramp);
        map.setTile(25, 26, 1, t.ramp);
        fillRect(map, 27, 26, 30, 30, 2, t.flagstone);
        fillRect(map, 26, 27, 26, 28, 1, t.ramp);
        fillRect(map, 27, 27, 27, 28, 2, t.ramp);

        EntityWorld world = new EntityWorld();
        EntityId playerId = spawnPlayer(world, map, classId, new GridCoord(3, 6), carried, catalog, t.asphalt);

        // 4 Cofres de botín
        spawnLoot(world, map, "loot_supply_crate", "Suministros del Canal Oeste", new GridCoord(5, 22),
                classSupplyPack(catalog, classId, 1), t.scorched);
        spawnLoot(world, map, "loot_supply_crate", "Caja de Esclusa Norte", new GridCoord(14, 4),
                classSupplyPack(catalog, classId, 2), t.scorched);
        spawnLoot(world, map, "loot_reliquary", "Relicario Sumergido", new GridCoord(14, 28),
                classSupplyPack(catalog, classId, 2), t.scorched);
        spawnLoot(world, map, "loot_supply_crate", "Reserva del Bombeo", new GridCoord(28, 24),
                classSupplyPack(catalog, classId, 1), t.flagstone);

        // 3 Glifos Rúnicos (2 requeridos) + 2 Altares
        spawnGlyph(world, map, new GridCoord(5, 26), 50, 20, t.scorched);
        spawnGlyph(world, map, new GridCoord(15, 4), 50, 20, t.scorched);
        spawnGlyph(world, map, new GridCoord(25, 6), 50, 25, t.scorched);

        spawnShrine(world, map, "shrine_purity", "Altar Purificador del Acueducto",
                new GridCoord(13, 15), BlessingKind.PURITY, 60, t.asphalt);
        spawnShrine(world, map, "shrine_vitality", "Altar de Piedra Viva",
                new GridCoord(24, 15), BlessingKind.VITALITY, 25, t.asphalt);

        // Portal al Nivel 3
        spawnPortal(world, map, new GridCoord(29, 28), 3, 2, false, false, t.flagstone);

        // 12 Enemigos (incluye nuevo Ballestero de Ceniza a distancia)
        spawnGhoul(world, map, new GridCoord(8, 6), 1.12, t.flagstone);
        spawnGhoul(world, map, new GridCoord(8, 23), 1.12, t.flagstone);
        spawnGhoul(world, map, new GridCoord(13, 8), 1.12, t.asphalt);
        spawnGhoul(world, map, new GridCoord(22, 25), 1.12, t.asphalt);

        spawnRaider(world, map, new GridCoord(13, 22), 1.12, t.asphalt);
        spawnRaider(world, map, new GridCoord(18, 5), 1.12, t.flagstone);
        spawnRaider(world, map, new GridCoord(22, 16), 1.12, t.asphalt);
        spawnRaider(world, map, new GridCoord(26, 25), 1.12, t.flagstone);

        spawnMarksman(world, map, new GridCoord(15, 15), 1.10, t.asphalt);
        spawnMarksman(world, map, new GridCoord(24, 7), 1.10, t.scorched);

        spawnStalker(world, map, new GridCoord(24, 21), 1.12, t.asphalt);
        spawnStalker(world, map, new GridCoord(28, 28), 1.15, t.flagstone);

        spawnProp(world, map, "prop_brazier", "Brasero de Esclusa", new GridCoord(12, 15));
        spawnProp(world, map, "prop_obelisk", "Estela Hidráulica", new GridCoord(28, 27));

        return new LevelSetup(2, "Nivel 2 — Acueductos de Escoria", 2, map, world, playerId);
    }

    // =========================================================================
    // NIVEL 3 — Claustro de los Sellos Rotos (36 x 36 = 1,296 casillas, ~16 enemigos)
    // =========================================================================
    private static LevelSetup buildLevel3ClaustroSellos(
            CoreContentCatalog catalog, CharacterClassId classId, CarriedPlayerState carried) {
        TerrainSet t = TerrainSet.from(catalog);
        IsometricMap map = new IsometricMap(36, 36, t.flagstone);

        // Patio hundido corrupto central (14..21, 14..21 en cota 0) rodeado de galerías cota 1
        fillRect(map, 8, 8, 27, 27, 1, t.flagstone);
        fillRect(map, 14, 14, 21, 21, 0, t.mire);
        fillRect(map, 16, 16, 19, 19, 0, t.flagstone);

        // Rampas exteriores hacia las galerías del claustro (cota 0 -> cota 1) y bajadas al patio central
        map.setTile(8, 17, 1, t.ramp);
        map.setTile(8, 18, 1, t.ramp);
        map.setTile(17, 8, 1, t.ramp);
        map.setTile(18, 8, 1, t.ramp);
        map.setTile(27, 17, 1, t.ramp);
        map.setTile(27, 18, 1, t.ramp);
        map.setTile(17, 27, 1, t.ramp);
        map.setTile(18, 27, 1, t.ramp);

        fillRect(map, 13, 17, 13, 18, 1, t.ramp);
        fillRect(map, 22, 17, 22, 18, 1, t.ramp);
        fillRect(map, 17, 13, 18, 13, 1, t.ramp);
        fillRect(map, 17, 22, 18, 22, 1, t.ramp);

        // Columnas monásticas que cortan visión (wall cutaway)
        placeWalls(map, t.wall, new int[][]{
                {11, 11}, {11, 12}, {24, 11}, {24, 12},
                {11, 23}, {11, 24}, {24, 23}, {24, 24},
                {6, 12}, {6, 13}, {6, 22}, {6, 23},
                {29, 12}, {29, 13}, {29, 22}, {29, 23}
        });

        // Capilla Noreste y Santuario Sureste (cota 2)
        fillRect(map, 28, 3, 33, 8, 2, t.flagstone);
        fillRect(map, 27, 5, 27, 6, 1, t.ramp);
        fillRect(map, 28, 5, 28, 6, 2, t.ramp);

        fillRect(map, 28, 28, 34, 34, 2, t.flagstone);
        fillRect(map, 27, 30, 27, 31, 1, t.ramp);
        fillRect(map, 28, 30, 28, 31, 2, t.ramp);

        EntityWorld world = new EntityWorld();
        EntityId playerId = spawnPlayer(world, map, classId, new GridCoord(3, 17), carried, catalog, t.flagstone);

        // 5 Contenedores (incluyendo armaduras avanzadas de clase)
        spawnLoot(world, map, "loot_supply_crate", "Ofrenda del Atrio", new GridCoord(5, 6),
                classSupplyPack(catalog, classId, 1), t.flagstone);
        spawnLoot(world, map, "loot_reliquary", "Relicario de la Capilla Norte", new GridCoord(32, 4), List.of(
                new ItemStack(catalog.items().getOrThrow("mage_astral_mantle"), 1),
                new ItemStack(catalog.items().getOrThrow("paladin_royal_aegis"), 1),
                new ItemStack(catalog.items().getOrThrow("rogue_eclipse_vest"), 1)
        ), t.flagstone);
        spawnLoot(world, map, "loot_supply_crate", "Alijo del Claustro Sur", new GridCoord(10, 31),
                classSupplyPack(catalog, classId, 2), t.flagstone);
        spawnLoot(world, map, "loot_reliquary", "Urna del Foso Central", new GridCoord(18, 18),
                classSupplyPack(catalog, classId, 2), t.flagstone);
        spawnLoot(world, map, "loot_supply_crate", "Suministros del Santuario", new GridCoord(30, 32),
                classSupplyPack(catalog, classId, 1), t.flagstone);

        // 3 Glifos Rúnicos (2 requeridos) + 2 Altares (Poder y Vitalidad)
        spawnGlyph(world, map, new GridCoord(31, 6), 65, 25, t.flagstone);
        spawnGlyph(world, map, new GridCoord(17, 17), 65, 25, t.flagstone);
        spawnGlyph(world, map, new GridCoord(6, 30), 65, 25, t.flagstone);

        spawnShrine(world, map, "shrine_might", "Altar de Fuerza Rúnica",
                new GridCoord(18, 10), BlessingKind.MIGHT, 5, t.flagstone);
        spawnShrine(world, map, "shrine_vitality", "Altar del Claustro",
                new GridCoord(25, 18), BlessingKind.VITALITY, 25, t.flagstone);

        // Portal al Nivel 4
        spawnPortal(world, map, new GridCoord(33, 33), 4, 2, false, false, t.flagstone);

        // 16 Enemigos (incluye Gólem de Reliquia blindado)
        spawnGhoul(world, map, new GridCoord(9, 17), 1.22, t.flagstone);
        spawnGhoul(world, map, new GridCoord(15, 16), 1.22, t.mire);
        spawnGhoul(world, map, new GridCoord(20, 19), 1.22, t.mire);
        spawnGhoul(world, map, new GridCoord(12, 29), 1.22, t.flagstone);

        spawnRaider(world, map, new GridCoord(13, 10), 1.22, t.flagstone);
        spawnRaider(world, map, new GridCoord(22, 10), 1.22, t.flagstone);
        spawnRaider(world, map, new GridCoord(13, 25), 1.22, t.flagstone);
        spawnRaider(world, map, new GridCoord(29, 6), 1.22, t.flagstone);

        spawnMarksman(world, map, new GridCoord(10, 14), 1.20, t.flagstone);
        spawnMarksman(world, map, new GridCoord(25, 14), 1.20, t.flagstone);
        spawnMarksman(world, map, new GridCoord(10, 21), 1.20, t.flagstone);
        spawnMarksman(world, map, new GridCoord(25, 21), 1.20, t.flagstone);

        spawnStalker(world, map, new GridCoord(30, 7), 1.22, t.flagstone);
        spawnStalker(world, map, new GridCoord(22, 26), 1.22, t.flagstone);
        spawnStalker(world, map, new GridCoord(30, 30), 1.25, t.flagstone);

        spawnRelicWarden(world, map, new GridCoord(32, 31), 1.0, t.flagstone);

        spawnProp(world, map, "prop_obelisk", "Obelisco del Claustro", new GridCoord(16, 18));
        spawnProp(world, map, "prop_brazier", "Brasero Ceremonial", new GridCoord(32, 33));

        return new LevelSetup(3, "Nivel 3 — Claustro de los Sellos Rotos", 2, map, world, playerId);
    }

    // =========================================================================
    // NIVEL 4 — Forja del Cráter Irradiado (40 x 40 = 1,600 casillas, ~21 enemigos)
    // =========================================================================
    private static LevelSetup buildLevel4ForjaCrater(
            CoreContentCatalog catalog, CharacterClassId classId, CarriedPlayerState carried) {
        TerrainSet t = TerrainSet.from(catalog);
        IsometricMap map = new IsometricMap(40, 40, t.scorched);

        // Grietas de abismo irradiado dividiendo la caldera, cruzadas por calzadas escalonadas
        fillRect(map, 12, 3, 14, 36, 0, t.chasm);
        fillRect(map, 25, 3, 27, 36, 0, t.chasm);

        // Pasarelas de cruce Oeste -> Centro -> Este
        buildBridgeEastWest(map, t, 10, 16, 8, 10);
        buildBridgeEastWest(map, t, 10, 16, 28, 30);
        buildBridgeEastWest(map, t, 23, 29, 6, 8);
        buildBridgeEastWest(map, t, 23, 29, 19, 21);
        buildBridgeEastWest(map, t, 23, 29, 32, 34);

        // Charcos radiactivos/arcanos en la fundición central
        fillRect(map, 17, 12, 22, 15, 0, t.mire);
        fillRect(map, 17, 24, 22, 27, 0, t.mire);

        // Dos fundiciones elevadas (Norte y Sur, cota 2) y Plataforma de Mando SE (cota 3)
        fillRect(map, 16, 3, 22, 8, 1, t.flagstone);
        fillRect(map, 16, 5, 16, 6, 1, t.ramp);
        fillRect(map, 18, 4, 21, 7, 2, t.flagstone);
        fillRect(map, 17, 5, 17, 6, 1, t.ramp);
        fillRect(map, 18, 5, 18, 6, 2, t.ramp);

        fillRect(map, 31, 28, 38, 38, 1, t.flagstone);
        fillRect(map, 31, 32, 31, 34, 1, t.ramp);
        fillRect(map, 33, 30, 38, 38, 2, t.flagstone);
        fillRect(map, 32, 32, 32, 34, 1, t.ramp);
        fillRect(map, 33, 32, 33, 34, 2, t.ramp);
        fillRect(map, 35, 33, 38, 38, 3, t.flagstone);
        fillRect(map, 34, 34, 34, 36, 2, t.ramp);
        fillRect(map, 35, 34, 35, 36, 3, t.ramp);

        placeWalls(map, t.wall, new int[][]{
                {7, 14}, {8, 14}, {9, 14},
                {7, 24}, {8, 24}, {9, 24},
                {19, 18}, {20, 18}, {21, 18},
                {32, 12}, {33, 12}, {32, 22}, {33, 22}
        });

        EntityWorld world = new EntityWorld();
        EntityId playerId = spawnPlayer(world, map, classId, new GridCoord(3, 9), carried, catalog, t.scorched);

        // 6 Contenedores (incluye armas legendarias de clase)
        spawnLoot(world, map, "loot_supply_crate", "Suministros de Entrada", new GridCoord(5, 29),
                classSupplyPack(catalog, classId, 1), t.scorched);
        spawnLoot(world, map, "loot_reliquary", "Arca de la Fundición Norte", new GridCoord(20, 5), List.of(
                new ItemStack(catalog.items().getOrThrow("mage_cataclysm_staff"), 1),
                new ItemStack(catalog.items().getOrThrow("paladin_dawn_greatsword"), 1),
                new ItemStack(catalog.items().getOrThrow("rogue_phantom_razors"), 1)
        ), t.flagstone);
        spawnLoot(world, map, "loot_supply_crate", "Reserva del Puente Central", new GridCoord(19, 20),
                classSupplyPack(catalog, classId, 2), t.scorched);
        spawnLoot(world, map, "loot_supply_crate", "Alijo del Sector Este", new GridCoord(34, 7),
                classSupplyPack(catalog, classId, 1), t.scorched);
        spawnLoot(world, map, "loot_reliquary", "Relicario del Cráter", new GridCoord(35, 19),
                classSupplyPack(catalog, classId, 2), t.scorched);
        spawnLoot(world, map, "loot_supply_crate", "Bastimento del Mando", new GridCoord(34, 31),
                classSupplyPack(catalog, classId, 1), t.flagstone);

        // 4 Glifos Rúnicos (3 requeridos) + 3 Altares
        spawnGlyph(world, map, new GridCoord(6, 33), 80, 25, t.scorched);
        spawnGlyph(world, map, new GridCoord(19, 6), 80, 25, t.flagstone);
        spawnGlyph(world, map, new GridCoord(20, 32), 80, 25, t.scorched);
        spawnGlyph(world, map, new GridCoord(35, 9), 80, 30, t.scorched);

        spawnShrine(world, map, "shrine_might", "Altar de la Forja",
                new GridCoord(8, 19), BlessingKind.MIGHT, 6, t.scorched);
        spawnShrine(world, map, "shrine_purity", "Altar Antirradiación",
                new GridCoord(21, 20), BlessingKind.PURITY, 80, t.scorched);
        spawnShrine(world, map, "shrine_vitality", "Altar del Mando",
                new GridCoord(32, 26), BlessingKind.VITALITY, 30, t.scorched);

        // Portal al Nivel 5 (Ciudadela Final)
        spawnPortal(world, map, new GridCoord(37, 36), 5, 3, false, false, t.flagstone);

        // 21 Enemigos
        spawnGhoul(world, map, new GridCoord(8, 9), 1.32, t.scorched);
        spawnGhoul(world, map, new GridCoord(8, 29), 1.32, t.scorched);
        spawnGhoul(world, map, new GridCoord(18, 13), 1.32, t.mire);
        spawnGhoul(world, map, new GridCoord(18, 26), 1.32, t.mire);

        spawnRaider(world, map, new GridCoord(15, 9), 1.32, t.flagstone);
        spawnRaider(world, map, new GridCoord(15, 29), 1.32, t.flagstone);
        spawnRaider(world, map, new GridCoord(21, 31), 1.32, t.scorched);
        spawnRaider(world, map, new GridCoord(31, 7), 1.32, t.scorched);
        spawnRaider(world, map, new GridCoord(32, 33), 1.32, t.flagstone);

        spawnMarksman(world, map, new GridCoord(11, 8), 1.30, t.flagstone);
        spawnMarksman(world, map, new GridCoord(19, 7), 1.30, t.flagstone);
        spawnMarksman(world, map, new GridCoord(24, 20), 1.30, t.flagstone);
        spawnMarksman(world, map, new GridCoord(33, 15), 1.30, t.scorched);
        spawnMarksman(world, map, new GridCoord(34, 29), 1.30, t.flagstone);

        spawnStalker(world, map, new GridCoord(20, 14), 1.32, t.mire);
        spawnStalker(world, map, new GridCoord(21, 25), 1.32, t.mire);
        spawnStalker(world, map, new GridCoord(35, 16), 1.32, t.scorched);
        spawnStalker(world, map, new GridCoord(36, 34), 1.35, t.flagstone);

        spawnRelicWarden(world, map, new GridCoord(18, 5), 1.15, t.flagstone);
        spawnRelicWarden(world, map, new GridCoord(31, 20), 1.15, t.scorched);
        spawnRelicWarden(world, map, new GridCoord(35, 35), 1.20, t.flagstone);

        spawnProp(world, map, "prop_brazier", "Fragua Rúnica", new GridCoord(19, 4));
        spawnProp(world, map, "prop_obelisk", "Pilar del Abismo", new GridCoord(36, 37));

        return new LevelSetup(4, "Nivel 4 — Forja del Cráter Irradiado", 3, map, world, playerId);
    }

    // =========================================================================
    // NIVEL 5 — Ciudadela del Rey Ceniza (44 x 44 = 1,936 casillas, ~26 + Jefe)
    // =========================================================================
    private static LevelSetup buildLevel5CiudadelaReyCeniza(
            CoreContentCatalog catalog, CharacterClassId classId, CarriedPlayerState carried) {
        TerrainSet t = TerrainSet.from(catalog);
        IsometricMap map = new IsometricMap(44, 44, t.asphalt);

        // Fosos exteriores de corrupción y abismo flanqueando la calzada real
        fillRect(map, 4, 14, 12, 16, 0, t.mire);
        fillRect(map, 14, 4, 16, 12, 0, t.mire);
        fillRect(map, 6, 32, 14, 35, 0, t.chasm);
        fillRect(map, 32, 6, 35, 14, 0, t.chasm);

        // Anillo 1: Atrio de los Juramentos (12..41, 12..41 en cota 1)
        fillRect(map, 12, 12, 41, 41, 1, t.flagstone);
        map.setTile(12, 8, 0, t.asphalt);
        map.setTile(12, 12, 1, t.ramp);
        map.setTile(13, 12, 1, t.ramp);
        map.setTile(12, 13, 1, t.ramp);
        map.setTile(12, 22, 1, t.ramp);
        map.setTile(22, 12, 1, t.ramp);

        // Anillo 2: Bastión Interior (22..41, 22..41 en cota 2)
        fillRect(map, 22, 22, 41, 41, 2, t.flagstone);
        fillRect(map, 21, 26, 21, 27, 1, t.ramp);
        fillRect(map, 22, 26, 22, 27, 2, t.ramp);
        fillRect(map, 26, 21, 27, 21, 1, t.ramp);
        fillRect(map, 26, 22, 27, 22, 2, t.ramp);

        // Anillo 3: Trono del Cataclismo (32..41, 32..41 en cota 3)
        fillRect(map, 32, 32, 41, 41, 3, t.flagstone);
        fillRect(map, 31, 35, 31, 36, 2, t.ramp);
        fillRect(map, 32, 35, 32, 36, 3, t.ramp);
        fillRect(map, 35, 31, 36, 31, 2, t.ramp);
        fillRect(map, 35, 32, 36, 32, 3, t.ramp);

        // Murallas y pilares reales
        placeWalls(map, t.wall, new int[][]{
                {9, 9}, {9, 10}, {10, 9},
                {17, 17}, {17, 18}, {18, 17},
                {17, 29}, {17, 30}, {29, 17}, {30, 17},
                {27, 27}, {27, 28}, {28, 27},
                {34, 34}, {34, 38}, {38, 34}
        });

        EntityWorld world = new EntityWorld();
        EntityId playerId = spawnPlayer(world, map, classId, new GridCoord(3, 3), carried, catalog, t.asphalt);

        // 7 Cofres y Relicarios Reales
        spawnLoot(world, map, "loot_supply_crate", "Intendencia de Vanguardia", new GridCoord(6, 9),
                classSupplyPack(catalog, classId, 1), t.asphalt);
        spawnLoot(world, map, "loot_supply_crate", "Alijo del Baluarte Sur", new GridCoord(5, 26),
                classSupplyPack(catalog, classId, 2), t.asphalt);
        spawnLoot(world, map, "loot_supply_crate", "Alijo del Baluarte Norte", new GridCoord(26, 5),
                classSupplyPack(catalog, classId, 2), t.asphalt);
        spawnLoot(world, map, "loot_reliquary", "Relicario del Ala Oeste", new GridCoord(15, 36), List.of(
                new ItemStack(catalog.items().getOrThrow("mage_astral_mantle"), 1),
                new ItemStack(catalog.items().getOrThrow("paladin_royal_aegis"), 1),
                new ItemStack(catalog.items().getOrThrow("rogue_eclipse_vest"), 1)
        ), t.flagstone);
        spawnLoot(world, map, "loot_reliquary", "Armería Real del Ala Norte", new GridCoord(36, 15), List.of(
                new ItemStack(catalog.items().getOrThrow("mage_cataclysm_staff"), 1),
                new ItemStack(catalog.items().getOrThrow("paladin_dawn_greatsword"), 1),
                new ItemStack(catalog.items().getOrThrow("rogue_phantom_razors"), 1)
        ), t.flagstone);
        spawnLoot(world, map, "loot_supply_crate", "Suministros del Bastión Interior", new GridCoord(25, 36),
                classSupplyPack(catalog, classId, 1), t.flagstone);
        spawnLoot(world, map, "loot_reliquary", "Tesoro de la Guardia Real", new GridCoord(36, 25),
                classSupplyPack(catalog, classId, 2), t.flagstone);

        // 4 Glifos del Sello Real (3 requeridos) + 3 Altares Reales
        spawnGlyph(world, map, new GridCoord(15, 20), 100, 30, t.flagstone);
        spawnGlyph(world, map, new GridCoord(20, 15), 100, 30, t.flagstone);
        spawnGlyph(world, map, new GridCoord(16, 38), 100, 30, t.flagstone);
        spawnGlyph(world, map, new GridCoord(38, 16), 100, 30, t.flagstone);

        spawnShrine(world, map, "shrine_vitality", "Altar de Sangre Real",
                new GridCoord(14, 14), BlessingKind.VITALITY, 35, t.flagstone);
        spawnShrine(world, map, "shrine_might", "Altar del Campeón Ceniza",
                new GridCoord(24, 24), BlessingKind.MIGHT, 8, t.flagstone);
        spawnShrine(world, map, "shrine_purity", "Fuente Sagrada del Trono",
                new GridCoord(30, 30), BlessingKind.PURITY, 100, t.flagstone);

        // Altar Final de la Victoria (requiere 3 Glifos + derrotar a Arconte Malakor)
        spawnPortal(world, map, new GridCoord(40, 40), 5, 3, true, true, t.flagstone);

        // 26 Enemigos + Jefe Final Arconte Malakor
        spawnGhoul(world, map, new GridCoord(8, 5), 1.40, t.asphalt);
        spawnGhoul(world, map, new GridCoord(5, 8), 1.40, t.asphalt);
        spawnGhoul(world, map, new GridCoord(8, 22), 1.40, t.asphalt);
        spawnGhoul(world, map, new GridCoord(22, 8), 1.40, t.asphalt);
        spawnGhoul(world, map, new GridCoord(14, 26), 1.40, t.flagstone);

        spawnRaider(world, map, new GridCoord(13, 15), 1.40, t.flagstone);
        spawnRaider(world, map, new GridCoord(15, 13), 1.40, t.flagstone);
        spawnRaider(world, map, new GridCoord(18, 34), 1.40, t.flagstone);
        spawnRaider(world, map, new GridCoord(34, 18), 1.40, t.flagstone);
        spawnRaider(world, map, new GridCoord(25, 29), 1.40, t.flagstone);

        spawnMarksman(world, map, new GridCoord(16, 16), 1.38, t.flagstone);
        spawnMarksman(world, map, new GridCoord(19, 25), 1.38, t.flagstone);
        spawnMarksman(world, map, new GridCoord(25, 19), 1.38, t.flagstone);
        spawnMarksman(world, map, new GridCoord(29, 24), 1.38, t.flagstone);
        spawnMarksman(world, map, new GridCoord(24, 29), 1.38, t.flagstone);
        spawnMarksman(world, map, new GridCoord(33, 36), 1.42, t.flagstone);

        spawnStalker(world, map, new GridCoord(15, 33), 1.40, t.flagstone);
        spawnStalker(world, map, new GridCoord(33, 15), 1.40, t.flagstone);
        spawnStalker(world, map, new GridCoord(27, 33), 1.40, t.flagstone);
        spawnStalker(world, map, new GridCoord(33, 27), 1.40, t.flagstone);
        spawnStalker(world, map, new GridCoord(36, 33), 1.45, t.flagstone);

        spawnRelicWarden(world, map, new GridCoord(22, 25), 1.25, t.flagstone);
        spawnRelicWarden(world, map, new GridCoord(25, 22), 1.25, t.flagstone);
        spawnRelicWarden(world, map, new GridCoord(32, 34), 1.30, t.flagstone);
        spawnRelicWarden(world, map, new GridCoord(34, 32), 1.30, t.flagstone);

        // Jefe Final: Arconte Malakor, Rey de la Ceniza
        spawnArchonBoss(world, map, new GridCoord(38, 38), t.flagstone);

        spawnProp(world, map, "prop_brazier", "Brasero del Trono Oeste", new GridCoord(36, 39));
        spawnProp(world, map, "prop_brazier", "Brasero del Trono Norte", new GridCoord(39, 36));
        spawnProp(world, map, "prop_obelisk", "Monolito del Rey Ceniza", new GridCoord(39, 39));

        return new LevelSetup(5, "Nivel 5 — Ciudadela del Rey Ceniza", 3, map, world, playerId);
    }

    // =========================================================================
    // EPÍLOGO DE CONFRONTACIÓN — Sala de las Riquezas de Herebos Fiel (22 x 22)
    // =========================================================================
    public static LevelSetup buildHerebosTreasureHall(
            CoreContentCatalog catalog, CharacterClassId classId, CarriedPlayerState carried) {
        TerrainDefinition marble = catalog.terrains().getOrThrow("gilded_marble");
        TerrainDefinition flagstone = catalog.terrains().getOrThrow("ancient_flagstone");
        TerrainDefinition ramp = catalog.terrains().getOrThrow("stone_ramp");
        TerrainDefinition goldPillar = catalog.terrains().getOrThrow("obsidian_gold_wall");

        IsometricMap map = new IsometricMap(22, 22, marble);

        // Estrado central ceremonial (7..14, 7..14 en cota 1) con rampas amplias en los 4 puntos cardinales
        fillRect(map, 7, 7, 14, 14, 1, marble);
        fillRect(map, 7, 10, 7, 11, 1, ramp);
        fillRect(map, 14, 10, 14, 11, 1, ramp);
        fillRect(map, 10, 7, 11, 7, 1, ramp);
        fillRect(map, 10, 14, 11, 14, 1, ramp);

        // Pasillo real de mármol
        fillRect(map, 2, 10, 6, 11, 0, flagstone);
        fillRect(map, 15, 10, 19, 11, 0, flagstone);

        // Columnas ornamentales doradas alrededor de la sala del tesoro
        placeWalls(map, goldPillar, new int[][]{
                {4, 4}, {4, 17}, {17, 4}, {17, 17},
                {8, 8}, {13, 8}, {8, 13}, {13, 13}
        });

        EntityWorld world = new EntityWorld();
        // El jugador irrumpe directamente cerca del centro lanzándose al combate
        EntityId playerId = spawnPlayer(world, map, classId, new GridCoord(9, 11), carried, catalog, marble);

        // Herebos Fiel, Vasallo de Malakor — jefe de mazmorra con salud reforzada, movimiento diagonal, jaulas de oro y Fase II
        spawnEnemy(
                world, map,
                HEREBOS_ARCHETYPE_ID,
                "Herebos Fiel, Vasallo de Malakor",
                new GridCoord(12, 11),
                420, 500, 14, DamageType.ARCANE_BLIGHT, 1.85, 1.45, 5,
                2.70, 14.0, 18.0, marble
        );

        // Riquezas, cofres reales, montones de oro y braseros luminosos decorando la sala
        spawnLoot(world, map, "loot_royal_treasury", "Arca Dorada del Tributo", new GridCoord(11, 8),
                classSupplyPack(catalog, classId, 1), marble);
        spawnLoot(world, map, "loot_royal_treasury", "Cofre de Gemas Consagradas", new GridCoord(11, 13),
                classSupplyPack(catalog, classId, 2), marble);

        int[][] treasureCoords = {
                {5, 6}, {6, 5}, {15, 5}, {16, 6},
                {5, 15}, {6, 16}, {15, 16}, {16, 15},
                {10, 4}, {11, 4}, {10, 17}, {11, 17}
        };
        for (int[] tc : treasureCoords) {
            spawnProp(world, map, "prop_treasure_pile", "Montón de Riquezas", new GridCoord(tc[0], tc[1]));
        }
        spawnProp(world, map, "prop_brazier", "Brasero Dorado", new GridCoord(9, 9));
        spawnProp(world, map, "prop_brazier", "Brasero Dorado", new GridCoord(12, 9));
        spawnProp(world, map, "prop_brazier", "Brasero Dorado", new GridCoord(9, 12));
        spawnProp(world, map, "prop_brazier", "Brasero Dorado", new GridCoord(12, 12));

        return new LevelSetup(5, "Sala de las Riquezas — Herebos Fiel", 0, map, world, playerId);
    }

    /**
     * Spawns the shimmering exit portal at the center of the Golden Treasure Hall once Herebos Fiel falls.
     */
    public static EntityId spawnHerebosCenterExit(EntityWorld world, IsometricMap map) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(map, "map");
        GridCoord center = new GridCoord(map.width() / 2, map.height() / 2);
        if (!map.isWalkable(center)) {
            TerrainDefinition marble = map.tileAt(center).terrain();
            int elev = map.tileAt(center).elevation();
            map.setTile(center.col(), center.row(), elev, marble);
        }
        EntityId exitId = world.createEntity();
        world.addComponent(exitId, new IdentityComponent(
                HEREBOS_EXIT_ARCHETYPE_ID,
                "Portal de Salida (Fin de la Demo)",
                LogicalRole.LOOT));
        world.addComponent(exitId, new TransformComponent(
                center.toCenterWorldPos(map.tileAt(center).elevation()),
                CompassDirection.NW,
                false));
        world.addComponent(exitId, new LevelPortalComponent(5, 0, false, true));
        return exitId;
    }

    // =========================================================================
    // Constructores auxiliares deterministas y seguros
    // =========================================================================

    private record TerrainSet(
            TerrainDefinition scorched,
            TerrainDefinition asphalt,
            TerrainDefinition flagstone,
            TerrainDefinition ramp,
            TerrainDefinition mire,
            TerrainDefinition wall,
            TerrainDefinition rubble,
            TerrainDefinition chasm
    ) {
        static TerrainSet from(CoreContentCatalog catalog) {
            return new TerrainSet(
                    catalog.terrains().getOrThrow("scorched_earth"),
                    catalog.terrains().getOrThrow("cracked_asphalt"),
                    catalog.terrains().getOrThrow("ancient_flagstone"),
                    catalog.terrains().getOrThrow("stone_ramp"),
                    catalog.terrains().getOrThrow("blighted_mire"),
                    catalog.terrains().getOrThrow("ruined_wall"),
                    catalog.terrains().getOrThrow("collapsed_rubble"),
                    catalog.terrains().getOrThrow("irradiated_chasm")
            );
        }
    }

    private static void fillRect(
            IsometricMap map, int c0, int r0, int c1, int r1, int elevation, TerrainDefinition terrain) {
        int minC = Math.max(0, Math.min(c0, c1));
        int maxC = Math.min(map.width() - 1, Math.max(c0, c1));
        int minR = Math.max(0, Math.min(r0, r1));
        int maxR = Math.min(map.height() - 1, Math.max(r0, r1));
        for (int c = minC; c <= maxC; c++) {
            for (int r = minR; r <= maxR; r++) {
                map.setTile(c, r, elevation, terrain);
            }
        }
    }

    private static void buildBridgeEastWest(
            IsometricMap map, TerrainSet t, int colStart, int colEnd, int rowTop, int rowBottom) {
        fillRect(map, colStart + 1, rowTop, colEnd - 1, rowBottom, 1, t.flagstone);
        for (int r = rowTop; r <= rowBottom; r++) {
            map.setTile(colStart, r, 1, t.ramp);
            map.setTile(colEnd, r, 1, t.ramp);
        }
    }

    private static void placeWalls(IsometricMap map, TerrainDefinition wall, int[][] coords) {
        for (int[] w : coords) {
            if (map.inBounds(w[0], w[1])) {
                map.setTile(w[0], w[1], 2, wall);
            }
        }
    }

    private static void ensureWalkable(IsometricMap map, GridCoord tile, TerrainDefinition fallback) {
        if (!map.isWalkable(tile)) {
            int elev = map.inBounds(tile) ? map.tileAt(tile).elevation() : 0;
            map.setTile(tile.col(), tile.row(), elev, fallback);
        }
    }

    private static List<ItemStack> classSupplyPack(
            CoreContentCatalog catalog, CharacterClassId classId, int variant) {
        return switch (classId) {
            case MAGE -> variant == 1
                    ? List.of(
                            new ItemStack(catalog.items().getOrThrow("mage_ether_phial"), 2),
                            new ItemStack(catalog.items().getOrThrow("mage_arcane_orb"), 2))
                    : List.of(
                            new ItemStack(catalog.items().getOrThrow("mage_ward_scroll"), 2),
                            new ItemStack(catalog.items().getOrThrow("mage_ether_phial"), 1));
            case PALADIN -> variant == 1
                    ? List.of(
                            new ItemStack(catalog.items().getOrThrow("paladin_sanctified_seal"), 2),
                            new ItemStack(catalog.items().getOrThrow("stimpak_salve"), 2))
                    : List.of(
                            new ItemStack(catalog.items().getOrThrow("ration_pack"), 2),
                            new ItemStack(catalog.items().getOrThrow("paladin_sanctified_seal"), 1));
            case ROGUE -> variant == 1
                    ? List.of(
                            new ItemStack(catalog.items().getOrThrow("rogue_smoke_vial"), 2),
                            new ItemStack(catalog.items().getOrThrow("ration_pack"), 2))
                    : List.of(
                            new ItemStack(catalog.items().getOrThrow("stimpak_salve"), 2),
                            new ItemStack(catalog.items().getOrThrow("rogue_smoke_vial"), 1));
        };
    }

    private static EntityId spawnPlayer(
            EntityWorld world,
            IsometricMap map,
            CharacterClassId classId,
            GridCoord start,
            CarriedPlayerState carried,
            CoreContentCatalog catalog,
            TerrainDefinition fallbackTerrain) {
        ensureWalkable(map, start, fallbackTerrain);
        ClassSpecification spec = CharacterClassCatalog.specificationFor(classId);
        EntityId playerId = world.createEntity();
        world.addComponent(playerId, new IdentityComponent(
                spec.view().archetypeId(),
                spec.view().displayName(),
                LogicalRole.PLAYER
        ));
        world.addComponent(playerId, new TransformComponent(
                start.toCenterWorldPos(map.tileAt(start).elevation()),
                CompassDirection.SE,
                true
        ));
        world.addComponent(playerId, new NavigationComponent(spec.view().moveSpeed()));
        world.addComponent(playerId, new CombatActionComponent());

        if (carried != null) {
            carried.dialogue().endConversation();
            world.addComponent(playerId, carried.health());
            world.addComponent(playerId, carried.combatStats());
            world.addComponent(playerId, carried.inventory());
            world.addComponent(playerId, carried.equipment());
            world.addComponent(playerId, carried.survival());
            world.addComponent(playerId, carried.dialogue());
        } else {
            world.addComponent(playerId, new HealthComponent(spec.view().baseHp(), spec.view().baseHp(), 0));
            world.addComponent(playerId, new CombatStatsComponent(
                    spec.baseAttackDamage(),
                    spec.primaryDamageType(),
                    spec.attackRange(),
                    spec.attackCooldownSeconds(),
                    spec.critChance(),
                    spec.critMultiplier(),
                    spec.armorPenetration(),
                    spec.resistances()
            ));
            InventoryComponent playerInv = new InventoryComponent(8, spec.maxCarryWeight());
            for (Map.Entry<String, Integer> entry : spec.startingInventoryItems().entrySet()) {
                playerInv.addItem(catalog.items().getOrThrow(entry.getKey()), entry.getValue());
            }
            world.addComponent(playerId, playerInv);

            EquipmentComponent startingGear = new EquipmentComponent();
            for (String itemId : spec.startingEquippedItemIds()) {
                startingGear.equip(catalog.items().getOrThrow(itemId));
            }
            world.addComponent(playerId, startingGear);
            world.addComponent(playerId, new SurvivalStatsComponent(spec.view().baseStamina(), 100, 1));
            world.addComponent(playerId, new ActiveDialogueComponent());
        }
        return playerId;
    }

    private static void spawnChronicler(
            EntityWorld world, IsometricMap map, GridCoord tile, TerrainDefinition fallback) {
        ensureWalkable(map, tile, fallback);
        EntityId npcId = world.createEntity();
        world.addComponent(npcId, new IdentityComponent("npc_chronicler", "Cronista Vael", LogicalRole.NPC));
        world.addComponent(npcId, new TransformComponent(
                tile.toCenterWorldPos(map.tileAt(tile).elevation()),
                CompassDirection.SW,
                true
        ));
        world.addComponent(npcId, new HealthComponent(120, 120, 0));
        world.addComponent(npcId, new CombatActionComponent());
        world.addComponent(npcId, new DialogueSpeakerComponent("Cronista Vael", "vael_ruins_intro"));
    }

    private static void spawnLoot(
            EntityWorld world,
            IsometricMap map,
            String archetypeId,
            String displayName,
            GridCoord tile,
            List<ItemStack> items,
            TerrainDefinition fallback) {
        ensureWalkable(map, tile, fallback);
        EntityId id = world.createEntity();
        world.addComponent(id, new IdentityComponent(archetypeId, displayName, LogicalRole.LOOT));
        world.addComponent(id, new TransformComponent(
                tile.toCenterWorldPos(map.tileAt(tile).elevation()),
                CompassDirection.S,
                false
        ));
        world.addComponent(id, new LootContainerComponent(items));
    }

    private static void spawnShrine(
            EntityWorld world,
            IsometricMap map,
            String archetypeId,
            String displayName,
            GridCoord tile,
            BlessingKind kind,
            int magnitude,
            TerrainDefinition fallback) {
        ensureWalkable(map, tile, fallback);
        EntityId id = world.createEntity();
        world.addComponent(id, new IdentityComponent(archetypeId, displayName, LogicalRole.LOOT));
        world.addComponent(id, new TransformComponent(
                tile.toCenterWorldPos(map.tileAt(tile).elevation()),
                CompassDirection.S,
                false
        ));
        world.addComponent(id, new InteractiveShrineComponent(kind, magnitude));
    }

    private static void spawnGlyph(
            EntityWorld world,
            IsometricMap map,
            GridCoord tile,
            int xpReward,
            int staminaBonus,
            TerrainDefinition fallback) {
        ensureWalkable(map, tile, fallback);
        EntityId id = world.createEntity();
        world.addComponent(id, new IdentityComponent("collectible_glyph", "Glifo del Sello Rúnico", LogicalRole.LOOT));
        world.addComponent(id, new TransformComponent(
                tile.toCenterWorldPos(map.tileAt(tile).elevation()),
                CompassDirection.S,
                false
        ));
        world.addComponent(id, new CollectibleGlyphComponent(xpReward, staminaBonus));
    }

    private static void spawnPortal(
            EntityWorld world,
            IsometricMap map,
            GridCoord tile,
            int targetLevel,
            int requiredGlyphs,
            boolean requiresBoss,
            boolean victoryAltar,
            TerrainDefinition fallback) {
        ensureWalkable(map, tile, fallback);
        EntityId id = world.createEntity();
        String arch = victoryAltar ? "victory_altar" : "level_portal";
        String name = victoryAltar
                ? "Altar de la Ascensión (Fin de Campaña)"
                : "Portal Rúnico → Nivel " + targetLevel;
        world.addComponent(id, new IdentityComponent(arch, name, LogicalRole.LOOT));
        world.addComponent(id, new TransformComponent(
                tile.toCenterWorldPos(map.tileAt(tile).elevation()),
                CompassDirection.NW,
                false
        ));
        world.addComponent(id, new LevelPortalComponent(targetLevel, requiredGlyphs, requiresBoss, victoryAltar));
    }

    private static void spawnGhoul(
            EntityWorld world, IsometricMap map, GridCoord tile, double scale, TerrainDefinition fallback) {
        spawnEnemy(world, map, "wasteland_ghoul", "Necrófago Cenizo", tile,
                (int) Math.round(45 * scale), (int) Math.round(40 * scale),
                (int) Math.round(11 * scale), DamageType.PHYSICAL, 1.55, 1.05, 1,
                2.65, 5.2, 9.5, fallback);
    }

    private static void spawnRaider(
            EntityWorld world, IsometricMap map, GridCoord tile, double scale, TerrainDefinition fallback) {
        spawnEnemy(world, map, "ash_raider", "Saqueador del Cráter", tile,
                (int) Math.round(65 * scale), (int) Math.round(60 * scale),
                (int) Math.round(14 * scale), DamageType.PHYSICAL, 1.65, 1.15, 3,
                2.45, 5.5, 10.5, fallback);
    }

    private static void spawnMarksman(
            EntityWorld world, IsometricMap map, GridCoord tile, double scale, TerrainDefinition fallback) {
        spawnEnemy(world, map, "ash_marksman", "Ballestero de Ceniza", tile,
                (int) Math.round(52 * scale), (int) Math.round(65 * scale),
                (int) Math.round(15 * scale), DamageType.PHYSICAL, 4.75, 1.35, 2,
                2.25, 6.5, 11.0, fallback);
    }

    private static void spawnStalker(
            EntityWorld world, IsometricMap map, GridCoord tile, double scale, TerrainDefinition fallback) {
        spawnEnemy(world, map, "blight_stalker", "Acechador Arcano", tile,
                (int) Math.round(78 * scale), (int) Math.round(85 * scale),
                (int) Math.round(16 * scale), DamageType.ARCANE_BLIGHT, 2.10, 1.20, 2,
                2.55, 5.6, 10.0, fallback);
    }

    private static void spawnRelicWarden(
            EntityWorld world, IsometricMap map, GridCoord tile, double scale, TerrainDefinition fallback) {
        spawnEnemy(world, map, "relic_warden", "Gólem de Reliquia", tile,
                (int) Math.round(135 * scale), (int) Math.round(130 * scale),
                (int) Math.round(22 * scale), DamageType.PHYSICAL, 1.85, 1.45, 7,
                1.95, 5.4, 9.5, fallback);
    }

    private static void spawnArchonBoss(
            EntityWorld world, IsometricMap map, GridCoord tile, TerrainDefinition fallback) {
        spawnEnemy(world, map, BOSS_ARCHETYPE_ID, "Arconte Malakor, Rey de la Ceniza", tile,
                280, 400, 28, DamageType.ARCANE_BLIGHT, 2.80, 1.15, 8,
                2.40, 7.2, 12.0, fallback);
    }

    private static void spawnEnemy(
            EntityWorld world,
            IsometricMap map,
            String archetypeId,
            String displayName,
            GridCoord tile,
            int hp,
            int xpReward,
            int attackDamage,
            DamageType damageType,
            double attackRange,
            double attackCooldown,
            int armor,
            double speed,
            double aggroRange,
            double leashRange,
            TerrainDefinition fallback) {
        ensureWalkable(map, tile, fallback);
        EntityId id = world.createEntity();
        world.addComponent(id, new IdentityComponent(archetypeId, displayName, LogicalRole.ENEMY));
        world.addComponent(id, new TransformComponent(
                tile.toCenterWorldPos(map.tileAt(tile).elevation()),
                CompassDirection.NW,
                true
        ));
        world.addComponent(id, new NavigationComponent(speed));
        world.addComponent(id, new HealthComponent(hp, hp, xpReward));
        world.addComponent(id, new CombatStatsComponent(
                attackDamage,
                damageType,
                attackRange,
                attackCooldown,
                0.12,
                1.45,
                1,
                new ResistanceProfile(armor, Map.of(
                        DamageType.PHYSICAL, 0.08,
                        DamageType.ARCANE_BLIGHT, archetypeId.contains("stalker") || archetypeId.equals(BOSS_ARCHETYPE_ID) ? 0.20 : 0.05
                ))
        ));
        world.addComponent(id, new CombatActionComponent());
        world.addComponent(id, new AiBehaviorComponent(aggroRange, leashRange, tile));
    }

    private static void spawnProp(
            EntityWorld world, IsometricMap map, String archetypeId, String displayName, GridCoord tile) {
        if (!map.inBounds(tile)) {
            return;
        }
        EntityId id = world.createEntity();
        world.addComponent(id, new IdentityComponent(archetypeId, displayName, LogicalRole.PROP));
        world.addComponent(id, new TransformComponent(
                tile.toCenterWorldPos(map.tileAt(tile).elevation()),
                CompassDirection.S,
                false
        ));
    }
}
