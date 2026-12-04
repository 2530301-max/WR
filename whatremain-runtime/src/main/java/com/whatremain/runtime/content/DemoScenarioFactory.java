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

/**
 * Constructs the playable Phase 1 wasteland ruin vertical slice ("Ruinas del Bastión Ceniza").
 */
public final class DemoScenarioFactory {

    private DemoScenarioFactory() {
    }

    public record DemoWorldSetup(
            IsometricMap map,
            EntityWorld world,
            EntityId playerId
    ) {
    }

    public static DemoWorldSetup buildDemo(CoreContentCatalog catalog) {
        return buildScenario(catalog, null);
    }

    public static DemoWorldSetup buildForClass(CoreContentCatalog catalog, CharacterClassId classId) {
        return buildScenario(catalog, java.util.Objects.requireNonNull(classId, "classId"));
    }

    private static DemoWorldSetup buildScenario(CoreContentCatalog catalog, CharacterClassId classId) {
        TerrainDefinition scorched = catalog.terrains().getOrThrow("scorched_earth");
        TerrainDefinition asphalt = catalog.terrains().getOrThrow("cracked_asphalt");
        TerrainDefinition flagstone = catalog.terrains().getOrThrow("ancient_flagstone");
        TerrainDefinition ramp = catalog.terrains().getOrThrow("stone_ramp");
        TerrainDefinition mire = catalog.terrains().getOrThrow("blighted_mire");
        TerrainDefinition wall = catalog.terrains().getOrThrow("ruined_wall");
        TerrainDefinition rubble = catalog.terrains().getOrThrow("collapsed_rubble");
        TerrainDefinition chasm = catalog.terrains().getOrThrow("irradiated_chasm");

        IsometricMap map = new IsometricMap(16, 16, scorched);

        // Cracked pre-cataclysm road running west-to-east and curving south
        for (int c = 1; c <= 10; c++) {
            map.setTile(c, 4, 0, asphalt);
            map.setTile(c, 5, 0, asphalt);
        }
        for (int r = 5; r <= 10; r++) {
            map.setTile(8, r, 0, asphalt);
            map.setTile(9, r, 0, asphalt);
        }

        // Ruined perimeter & sight-blocking interior walls (elevation 2)
        int[][] wallCoords = {
                {7, 1}, {7, 2}, {7, 3},
                {4, 8}, {5, 8}, {6, 8},
                {10, 4}, {11, 4}, {12, 4}
        };
        for (int[] w : wallCoords) {
            map.setTile(w[0], w[1], 2, wall);
        }

        // Collapsed rubble & irradiated chasm hazards
        map.setTile(2, 9, 1, rubble);
        map.setTile(3, 9, 1, rubble);
        map.setTile(5, 12, 0, chasm);
        map.setTile(6, 12, 0, chasm);
        map.setTile(5, 13, 0, chasm);

        // Blighted radioactive mire patch
        map.setTile(6, 6, 0, mire);
        map.setTile(7, 6, 0, mire);
        map.setTile(6, 7, 0, mire);

        // Elevated ancient sanctuary terrace in the SE quadrant:
        // Tier 1 stone apron & ramps (elevation 1)
        for (int c = 10; c <= 14; c++) {
            for (int r = 9; r <= 14; r++) {
                map.setTile(c, r, 1, flagstone);
            }
        }
        map.setTile(10, 9, 1, ramp);
        map.setTile(10, 10, 1, ramp);

        // Tier 2 inner sanctuary dais (elevation 2) with walkable ramp transition
        for (int c = 12; c <= 14; c++) {
            for (int r = 11; r <= 14; r++) {
                map.setTile(c, r, 2, flagstone);
            }
        }
        map.setTile(11, 11, 1, ramp);
        map.setTile(12, 11, 2, ramp);

        EntityWorld world = new EntityWorld();

        // 1. Player Survivor (either classic demo survivor or selected ARPG class)
        EntityId playerId = world.createEntity();
        GridCoord playerStart = new GridCoord(2, 3);
        if (classId == null) {
            world.addComponent(playerId, new IdentityComponent("survivor_wanderer", "Errante del Yermo", LogicalRole.PLAYER));
            world.addComponent(playerId, new TransformComponent(
                    playerStart.toCenterWorldPos(map.tileAt(playerStart).elevation()),
                    CompassDirection.SE,
                    true
            ));
            world.addComponent(playerId, new NavigationComponent(4.2));
            world.addComponent(playerId, new HealthComponent(100, 100, 0));
            world.addComponent(playerId, new CombatStatsComponent(
                    20,
                    DamageType.PHYSICAL,
                    1.75,
                    0.65,
                    0.20,
                    1.50,
                    2,
                    new ResistanceProfile(3, Map.of(
                            DamageType.PHYSICAL, 0.10,
                            DamageType.ARCANE_BLIGHT, 0.15,
                            DamageType.RADIATION, 0.15
                    ))
            ));
            world.addComponent(playerId, new CombatActionComponent());
            InventoryComponent playerInv = new InventoryComponent(8, 35.0);
            playerInv.addItem(catalog.items().getOrThrow("stimpak_salve"), 2);
            playerInv.addItem(catalog.items().getOrThrow("ration_pack"), 2);
            world.addComponent(playerId, playerInv);
            world.addComponent(playerId, new EquipmentComponent());
            world.addComponent(playerId, new SurvivalStatsComponent(100, 100, 1));
            world.addComponent(playerId, new ActiveDialogueComponent());
        } else {
            ClassSpecification spec = CharacterClassCatalog.specificationFor(classId);
            world.addComponent(playerId, new IdentityComponent(
                    spec.view().archetypeId(),
                    spec.view().displayName(),
                    LogicalRole.PLAYER
            ));
            world.addComponent(playerId, new TransformComponent(
                    playerStart.toCenterWorldPos(map.tileAt(playerStart).elevation()),
                    CompassDirection.SE,
                    true
            ));
            world.addComponent(playerId, new NavigationComponent(spec.view().moveSpeed()));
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
            world.addComponent(playerId, new CombatActionComponent());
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

        // 2. NPC Chronicler Vael
        EntityId npcId = world.createEntity();
        GridCoord npcTile = new GridCoord(5, 3);
        world.addComponent(npcId, new IdentityComponent("npc_chronicler", "Cronista Vael", LogicalRole.NPC));
        world.addComponent(npcId, new TransformComponent(
                npcTile.toCenterWorldPos(map.tileAt(npcTile).elevation()),
                CompassDirection.SW,
                true
        ));
        world.addComponent(npcId, new HealthComponent(120, 120, 0));
        world.addComponent(npcId, new CombatActionComponent());
        world.addComponent(npcId, new DialogueSpeakerComponent("Cronista Vael", "vael_ruins_intro"));

        // 3. Lootable Supply Cache (West courtyard)
        EntityId crateId = world.createEntity();
        GridCoord crateTile = new GridCoord(3, 6);
        world.addComponent(crateId, new IdentityComponent("loot_supply_crate", "Caja de Suministros", LogicalRole.LOOT));
        world.addComponent(crateId, new TransformComponent(
                crateTile.toCenterWorldPos(map.tileAt(crateTile).elevation()),
                CompassDirection.S,
                false
        ));
        world.addComponent(crateId, new LootContainerComponent(List.of(
                new ItemStack(catalog.items().getOrThrow("relic_blade"), 1),
                new ItemStack(catalog.items().getOrThrow("stimpak_salve"), 1)
        )));

        // 4. Lootable Bastion Reliquary (Elevated SE dais, elevation 2)
        EntityId reliquaryId = world.createEntity();
        GridCoord reliquaryTile = new GridCoord(13, 13);
        world.addComponent(reliquaryId, new IdentityComponent("loot_reliquary", "Relicario del Bastión", LogicalRole.LOOT));
        world.addComponent(reliquaryId, new TransformComponent(
                reliquaryTile.toCenterWorldPos(map.tileAt(reliquaryTile).elevation()),
                CompassDirection.NW,
                false
        ));
        world.addComponent(reliquaryId, new LootContainerComponent(List.of(
                new ItemStack(catalog.items().getOrThrow("ancient_relic_shard"), 1),
                new ItemStack(catalog.items().getOrThrow("warden_coat"), 1),
                new ItemStack(catalog.items().getOrThrow("mage_void_focus"), 1),
                new ItemStack(catalog.items().getOrThrow("paladin_relic_halberd"), 1),
                new ItemStack(catalog.items().getOrThrow("rogue_nightfang_blade"), 1)
        )));

        // 5. Hostile Enemies
        spawnEnemy(
                world, map,
                "wasteland_ghoul", "Necrófago Cenizo",
                new GridCoord(9, 6),
                45, 45, 11, DamageType.PHYSICAL, 1.55, 1.05, 1,
                2.6, 5.0, 9.0
        );
        spawnEnemy(
                world, map,
                "ash_raider", "Saqueador del Cráter",
                new GridCoord(11, 10),
                65, 65, 14, DamageType.PHYSICAL, 1.65, 1.15, 3,
                2.4, 5.2, 10.0
        );
        spawnEnemy(
                world, map,
                "blight_stalker", "Acechador Arcano",
                new GridCoord(13, 12),
                75, 90, 16, DamageType.ARCANE_BLIGHT, 1.75, 1.25, 2,
                2.5, 4.8, 9.0
        );

        // 6. Atmospheric Ruin Props
        spawnProp(world, map, "prop_brazier", "Brasero Rúnico", new GridCoord(5, 2));
        spawnProp(world, map, "prop_obelisk", "Obelisco Fracturado", new GridCoord(13, 11));

        return new DemoWorldSetup(map, world, playerId);
    }

    private static EntityId spawnEnemy(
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
            double leashRange
    ) {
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
                0.10,
                1.40,
                0,
                new ResistanceProfile(armor, Map.of(DamageType.PHYSICAL, 0.05))
        ));
        world.addComponent(id, new CombatActionComponent());
        world.addComponent(id, new AiBehaviorComponent(aggroRange, leashRange, tile));
        return id;
    }

    private static EntityId spawnProp(
            EntityWorld world,
            IsometricMap map,
            String archetypeId,
            String displayName,
            GridCoord tile
    ) {
        EntityId id = world.createEntity();
        world.addComponent(id, new IdentityComponent(archetypeId, displayName, LogicalRole.PROP));
        world.addComponent(id, new TransformComponent(
                tile.toCenterWorldPos(map.tileAt(tile).elevation()),
                CompassDirection.S,
                true
        ));
        return id;
    }
}
