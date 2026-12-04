package com.whatremain.runtime.content;

import com.whatremain.dialogue.model.DialogueCondition;
import com.whatremain.dialogue.model.DialogueEffect.ConsumeItemEffect;
import com.whatremain.dialogue.model.DialogueEffect.GrantItemEffect;
import com.whatremain.dialogue.model.DialogueEffect.GrantXpEffect;
import com.whatremain.dialogue.model.DialogueEffect.HealPlayerEffect;
import com.whatremain.dialogue.model.DialogueEffect.ModifyCorruptionEffect;
import com.whatremain.dialogue.model.DialogueEffect.SetFlagEffect;
import com.whatremain.dialogue.model.DialogueNode;
import com.whatremain.dialogue.model.DialogueOption;
import com.whatremain.dialogue.model.DialogueTree;
import com.whatremain.inventory.item.EquipmentSlot;
import com.whatremain.inventory.item.ItemCategory;
import com.whatremain.inventory.item.ItemDefinition;
import com.whatremain.inventory.item.ItemEffect;
import com.whatremain.inventory.item.ItemStyle;
import com.whatremain.kernel.asset.AssetId;
import com.whatremain.kernel.asset.DefinitionRegistry;
import com.whatremain.world.map.TerrainDefinition;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Pure logical content registries for terrains, items, and branching dialogues.
 */
public final class CoreContentCatalog {

    private final DefinitionRegistry<String, TerrainDefinition> terrains = new DefinitionRegistry<>("terrains");
    private final DefinitionRegistry<String, ItemDefinition> items = new DefinitionRegistry<>("items");
    private final DefinitionRegistry<String, DialogueTree> dialogues = new DefinitionRegistry<>("dialogues");

    public CoreContentCatalog() {
        registerTerrains();
        registerItems();
        registerDialogues();
    }

    public DefinitionRegistry<String, TerrainDefinition> terrains() {
        return terrains;
    }

    public DefinitionRegistry<String, ItemDefinition> items() {
        return items;
    }

    public DefinitionRegistry<String, DialogueTree> dialogues() {
        return dialogues;
    }

    private void registerTerrains() {
        terrains.register(new TerrainDefinition(
                "scorched_earth", AssetId.of("terrain:scorched_earth"), true, false, 0));
        terrains.register(new TerrainDefinition(
                "cracked_asphalt", AssetId.of("terrain:cracked_asphalt"), true, false, 0));
        terrains.register(new TerrainDefinition(
                "ancient_flagstone", AssetId.of("terrain:ancient_flagstone"), true, false, 0));
        terrains.register(new TerrainDefinition(
                "stone_ramp", AssetId.of("terrain:stone_ramp"), true, false, 0));
        terrains.register(new TerrainDefinition(
                "blighted_mire", AssetId.of("terrain:blighted_mire"), true, false, 5));
        terrains.register(new TerrainDefinition(
                "ruined_wall", AssetId.of("terrain:ruined_wall"), false, true, 0));
        terrains.register(new TerrainDefinition(
                "collapsed_rubble", AssetId.of("terrain:collapsed_rubble"), false, false, 0));
        terrains.register(new TerrainDefinition(
                "irradiated_chasm", AssetId.of("terrain:irradiated_chasm"), false, false, 0));
        terrains.register(new TerrainDefinition(
                "gilded_marble", AssetId.of("terrain:gilded_marble"), true, false, 0));
        terrains.register(new TerrainDefinition(
                "obsidian_gold_wall", AssetId.of("terrain:obsidian_gold_wall"), false, true, 0));
        terrains.register(new TerrainDefinition(
                "gilded_cracked_gold", AssetId.of("terrain:gilded_cracked_gold"), true, false, 0));
        terrains.register(new TerrainDefinition(
                "golden_cage", AssetId.of("terrain:golden_cage"), false, false, 0));
        terrains.register(new TerrainDefinition(
                "golden_fissure", AssetId.of("terrain:golden_fissure"), true, false, 0));
        terrains.register(new TerrainDefinition(
                "golden_suffocation_pit", AssetId.of("terrain:golden_suffocation_pit"), true, false, 6));
    }

    private void registerItems() {
        // --- Objetos universales / supervivencia física (no mágicos: vetados para el Mago) ---
        items.register(new ItemDefinition(
                "stimpak_salve",
                "Ungüento Purificador",
                ItemCategory.CONSUMABLE,
                AssetId.of("item:stimpak_salve"),
                0.5,
                5,
                Optional.empty(),
                ItemEffect.consumable(35, 10, 25),
                ItemStyle.SURVIVAL,
                Set.of("PALADIN", "ROGUE")
        ));
        items.register(new ItemDefinition(
                "ration_pack",
                "Ración de Ceniza",
                ItemCategory.CONSUMABLE,
                AssetId.of("item:ration_pack"),
                0.8,
                5,
                Optional.empty(),
                ItemEffect.consumable(15, 45, 0),
                ItemStyle.SURVIVAL,
                Set.of("PALADIN", "ROGUE")
        ));
        items.register(new ItemDefinition(
                "relic_blade",
                "Hoja Rúnica Templada",
                ItemCategory.WEAPON,
                AssetId.of("item:relic_blade"),
                3.2,
                1,
                Optional.of(EquipmentSlot.MAIN_HAND),
                ItemEffect.equipment(12, 0, 4),
                ItemStyle.HOLY_MARTIAL,
                Set.of("PALADIN", "ROGUE")
        ));
        items.register(new ItemDefinition(
                "warden_coat",
                "Gabardina de Guardián",
                ItemCategory.ARMOR,
                AssetId.of("item:warden_coat"),
                5.5,
                1,
                Optional.of(EquipmentSlot.BODY_ARMOR),
                ItemEffect.equipment(0, 5),
                ItemStyle.SURVIVAL,
                Set.of("PALADIN", "ROGUE")
        ));
        items.register(new ItemDefinition(
                "ancient_relic_shard",
                "Fragmento de Reliquia Arcana",
                ItemCategory.QUEST,
                AssetId.of("item:ancient_relic_shard"),
                0.3,
                1,
                Optional.empty(),
                ItemEffect.none(),
                ItemStyle.UNIVERSAL,
                Set.of()
        ));

        // --- Equipo, armas y objetos mágicos del MAGO (consumen y canalizan Vigor) ---
        items.register(new ItemDefinition(
                "mage_ash_staff",
                "Báculo de Ceniza Rúnica",
                ItemCategory.WEAPON,
                AssetId.of("item:mage_ash_staff"),
                2.2,
                1,
                Optional.of(EquipmentSlot.MAIN_HAND),
                ItemEffect.equipment(10, 0, 8),
                ItemStyle.MAGICAL,
                Set.of("MAGE")
        ));
        items.register(new ItemDefinition(
                "mage_runic_grimoire",
                "Grimorio del Sello Roto",
                ItemCategory.RELIC,
                AssetId.of("item:mage_runic_grimoire"),
                1.4,
                1,
                Optional.of(EquipmentSlot.OFF_HAND),
                ItemEffect.equipment(6, 2, 4),
                ItemStyle.MAGICAL,
                Set.of("MAGE")
        ));
        items.register(new ItemDefinition(
                "mage_arcane_robe",
                "Túnica del Tejehilos",
                ItemCategory.ARMOR,
                AssetId.of("item:mage_arcane_robe"),
                2.5,
                1,
                Optional.of(EquipmentSlot.BODY_ARMOR),
                ItemEffect.equipment(2, 3),
                ItemStyle.MAGICAL,
                Set.of("MAGE")
        ));
        items.register(new ItemDefinition(
                "mage_void_focus",
                "Foco del Vacío Carmesí",
                ItemCategory.RELIC,
                AssetId.of("item:mage_void_focus"),
                0.9,
                1,
                Optional.of(EquipmentSlot.RELIC_TALISMAN),
                ItemEffect.equipment(8, 2, 3),
                ItemStyle.MAGICAL,
                Set.of("MAGE")
        ));
        items.register(new ItemDefinition(
                "mage_arcane_orb",
                "Orbe de Descarga Arcana",
                ItemCategory.CONSUMABLE,
                AssetId.of("item:mage_arcane_orb"),
                0.6,
                5,
                Optional.empty(),
                ItemEffect.vigorPoweredConsumable(20, 0, 0, 32, 4.5),
                ItemStyle.MAGICAL,
                Set.of("MAGE")
        ));
        items.register(new ItemDefinition(
                "mage_ward_scroll",
                "Pergamino de Égida Arcana",
                ItemCategory.CONSUMABLE,
                AssetId.of("item:mage_ward_scroll"),
                0.3,
                5,
                Optional.empty(),
                ItemEffect.vigorPoweredConsumable(15, 45, 30, 0, 0.0),
                ItemStyle.MAGICAL,
                Set.of("MAGE")
        ));
        items.register(new ItemDefinition(
                "mage_ether_phial",
                "Vial de Éter Cenizo",
                ItemCategory.CONSUMABLE,
                AssetId.of("item:mage_ether_phial"),
                0.4,
                5,
                Optional.empty(),
                ItemEffect.consumable(25, 55, 15),
                ItemStyle.MAGICAL,
                Set.of("MAGE")
        ));

        // --- Equipo, armas y objetos consagrados del PALADÍN ---
        items.register(new ItemDefinition(
                "paladin_sun_mace",
                "Maza Juramentada del Bastión",
                ItemCategory.WEAPON,
                AssetId.of("item:paladin_sun_mace"),
                4.2,
                1,
                Optional.of(EquipmentSlot.MAIN_HAND),
                ItemEffect.equipment(11, 0, 5),
                ItemStyle.HOLY_MARTIAL,
                Set.of("PALADIN")
        ));
        items.register(new ItemDefinition(
                "paladin_aegis_shield",
                "Escudo de Égida Consagrada",
                ItemCategory.ARMOR,
                AssetId.of("item:paladin_aegis_shield"),
                5.0,
                1,
                Optional.of(EquipmentSlot.OFF_HAND),
                ItemEffect.equipment(2, 6),
                ItemStyle.HOLY_MARTIAL,
                Set.of("PALADIN")
        ));
        items.register(new ItemDefinition(
                "paladin_bastion_plate",
                "Coraza de Placas Consagradas",
                ItemCategory.ARMOR,
                AssetId.of("item:paladin_bastion_plate"),
                7.5,
                1,
                Optional.of(EquipmentSlot.BODY_ARMOR),
                ItemEffect.equipment(0, 7),
                ItemStyle.HOLY_MARTIAL,
                Set.of("PALADIN")
        ));
        items.register(new ItemDefinition(
                "paladin_relic_halberd",
                "Alabarda del Centinela",
                ItemCategory.WEAPON,
                AssetId.of("item:paladin_relic_halberd"),
                5.5,
                1,
                Optional.of(EquipmentSlot.MAIN_HAND),
                ItemEffect.equipment(16, 2, 7),
                ItemStyle.HOLY_MARTIAL,
                Set.of("PALADIN")
        ));
        items.register(new ItemDefinition(
                "paladin_sanctified_seal",
                "Sello Purificador del Juramento",
                ItemCategory.CONSUMABLE,
                AssetId.of("item:paladin_sanctified_seal"),
                0.5,
                5,
                Optional.empty(),
                ItemEffect.vigorPoweredConsumable(16, 40, 35, 0, 0.0),
                ItemStyle.HOLY_MARTIAL,
                Set.of("PALADIN")
        ));

        // --- Equipo, armas y objetos ágiles del LADRÓN ---
        items.register(new ItemDefinition(
                "rogue_twin_daggers",
                "Hojas Gemelas de Sombra",
                ItemCategory.WEAPON,
                AssetId.of("item:rogue_twin_daggers"),
                1.8,
                1,
                Optional.of(EquipmentSlot.MAIN_HAND),
                ItemEffect.equipment(9, 0, 3),
                ItemStyle.STEALTH_AGILITY,
                Set.of("ROGUE")
        ));
        items.register(new ItemDefinition(
                "rogue_parry_dirk",
                "Daga de Parada Silenciosa",
                ItemCategory.WEAPON,
                AssetId.of("item:rogue_parry_dirk"),
                1.1,
                1,
                Optional.of(EquipmentSlot.OFF_HAND),
                ItemEffect.equipment(5, 2, 2),
                ItemStyle.STEALTH_AGILITY,
                Set.of("ROGUE")
        ));
        items.register(new ItemDefinition(
                "rogue_shadow_cloak",
                "Capa de Acechador Cenizo",
                ItemCategory.ARMOR,
                AssetId.of("item:rogue_shadow_cloak"),
                2.0,
                1,
                Optional.of(EquipmentSlot.BODY_ARMOR),
                ItemEffect.equipment(2, 4),
                ItemStyle.STEALTH_AGILITY,
                Set.of("ROGUE")
        ));
        items.register(new ItemDefinition(
                "rogue_nightfang_blade",
                "Colmillo Nocturno",
                ItemCategory.WEAPON,
                AssetId.of("item:rogue_nightfang_blade"),
                2.1,
                1,
                Optional.of(EquipmentSlot.MAIN_HAND),
                ItemEffect.equipment(15, 0, 3),
                ItemStyle.STEALTH_AGILITY,
                Set.of("ROGUE")
        ));
        items.register(new ItemDefinition(
                "rogue_smoke_vial",
                "Vial de Bruma Sombría",
                ItemCategory.CONSUMABLE,
                AssetId.of("item:rogue_smoke_vial"),
                0.4,
                5,
                Optional.empty(),
                ItemEffect.vigorPoweredConsumable(12, 25, 15, 20, 2.5),
                ItemStyle.STEALTH_AGILITY,
                Set.of("ROGUE")
        ));

        // --- Equipo de alto rango (Niveles 3 a 5 de campaña) ---
        items.register(new ItemDefinition(
                "mage_cataclysm_staff",
                "Bastón del Cataclismo",
                ItemCategory.WEAPON,
                AssetId.of("item:mage_cataclysm_staff"),
                2.4,
                1,
                Optional.of(EquipmentSlot.MAIN_HAND),
                ItemEffect.equipment(18, 3, 10),
                ItemStyle.MAGICAL,
                Set.of("MAGE")
        ));
        items.register(new ItemDefinition(
                "mage_astral_mantle",
                "Manto Astral del Sello",
                ItemCategory.ARMOR,
                AssetId.of("item:mage_astral_mantle"),
                2.6,
                1,
                Optional.of(EquipmentSlot.BODY_ARMOR),
                ItemEffect.equipment(5, 6),
                ItemStyle.MAGICAL,
                Set.of("MAGE")
        ));
        items.register(new ItemDefinition(
                "paladin_dawn_greatsword",
                "Mandoble del Alba Ceniza",
                ItemCategory.WEAPON,
                AssetId.of("item:paladin_dawn_greatsword"),
                5.8,
                1,
                Optional.of(EquipmentSlot.MAIN_HAND),
                ItemEffect.equipment(20, 3, 7),
                ItemStyle.HOLY_MARTIAL,
                Set.of("PALADIN")
        ));
        items.register(new ItemDefinition(
                "paladin_royal_aegis",
                "Égida Real del Bastión",
                ItemCategory.ARMOR,
                AssetId.of("item:paladin_royal_aegis"),
                5.2,
                1,
                Optional.of(EquipmentSlot.OFF_HAND),
                ItemEffect.equipment(4, 10),
                ItemStyle.HOLY_MARTIAL,
                Set.of("PALADIN")
        ));
        items.register(new ItemDefinition(
                "rogue_phantom_razors",
                "Navajas Fantasma",
                ItemCategory.WEAPON,
                AssetId.of("item:rogue_phantom_razors"),
                1.9,
                1,
                Optional.of(EquipmentSlot.MAIN_HAND),
                ItemEffect.equipment(19, 0, 3),
                ItemStyle.STEALTH_AGILITY,
                Set.of("ROGUE")
        ));
        items.register(new ItemDefinition(
                "rogue_eclipse_vest",
                "Jubón del Eclipse",
                ItemCategory.ARMOR,
                AssetId.of("item:rogue_eclipse_vest"),
                2.3,
                1,
                Optional.of(EquipmentSlot.BODY_ARMOR),
                ItemEffect.equipment(4, 7),
                ItemStyle.STEALTH_AGILITY,
                Set.of("ROGUE")
        ));
    }

    private void registerDialogues() {
        DialogueNode root = new DialogueNode(
                "root",
                "Alto ahí, caminante. Las Ruinas del Bastión exhalan corrupción arcana y los necrófagos vigilan el altar elevado.",
                List.of(
                        new DialogueOption(
                                "ask_ruins",
                                "¿Qué ocurrió en este bastión?",
                                "lore_explain",
                                DialogueCondition.always(),
                                DialogueCondition.always(),
                                List.of(new SetFlagEffect("learned_bastion_lore"), new GrantXpEffect(25))
                        ),
                        new DialogueOption(
                                "request_aid",
                                "Necesito suministros para cruzar la ciénaga corrupta.",
                                "aid_granted",
                                DialogueCondition.missingFlag("vael_gifted_salve"),
                                DialogueCondition.always(),
                                List.of(
                                        new SetFlagEffect("vael_gifted_salve"),
                                        new GrantItemEffect("stimpak_salve", 1)
                                )
                        ),
                        new DialogueOption(
                                "deliver_shard",
                                "[Entregar Fragmento de Reliquia] Recuperé el núcleo del altar.",
                                "shard_reward",
                                DialogueCondition.missingFlag("delivered_relic_shard"),
                                DialogueCondition.requiresItem("ancient_relic_shard", 1),
                                List.of(
                                        new ConsumeItemEffect("ancient_relic_shard", 1),
                                        new SetFlagEffect("delivered_relic_shard"),
                                        new ModifyCorruptionEffect(-50),
                                        new HealPlayerEffect(50),
                                        new GrantXpEffect(120)
                                )
                        ),
                        DialogueOption.simple("leave", "Seguiré explorando las ruinas. [Cerrar]", null)
                )
        );

        DialogueNode lore = new DialogueNode(
                "lore_explain",
                "Cuando cayeron los sellos del Viejo Mundo, la radiación se fundió con la ceniza rúnica. En lo alto del santuario oriental aún reposa un Relicario intacto.",
                List.of(
                        DialogueOption.simple("back_root", "Entendido. Tengo otra pregunta.", "root"),
                        DialogueOption.simple("leave_from_lore", "Iré por ese relicario. [Cerrar]", null)
                )
        );

        DialogueNode aid = new DialogueNode(
                "aid_granted",
                "Toma este Ungüento Purificador. Úsalo desde tu inventario si la corrupción o las garras de los necrófagos te abruman.",
                List.of(
                        DialogueOption.simple("thanks_back", "Gracias, Cronista.", "root"),
                        DialogueOption.simple("thanks_close", "No lo desperdiciaré. [Cerrar]", null)
                )
        );

        DialogueNode reward = new DialogueNode(
                "shard_reward",
                "¡Por las cenizas de los Antiguos! Con este fragmento puedo estabilizar el sello local. Siente cómo retrocede la corrupción en tu sangre.",
                List.of(
                        DialogueOption.simple("finish_quest", "Que la luz ceniza nos guarde, Vael. [Cerrar]", null)
                )
        );

        dialogues.register(DialogueTree.ofNodes(
                "vael_ruins_intro",
                "root",
                List.of(root, lore, aid, reward)
        ));
    }
}
