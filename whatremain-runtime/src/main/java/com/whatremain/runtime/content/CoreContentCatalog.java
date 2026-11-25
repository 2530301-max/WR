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
import com.whatremain.kernel.asset.AssetId;
import com.whatremain.kernel.asset.DefinitionRegistry;
import com.whatremain.world.map.TerrainDefinition;

import java.util.List;
import java.util.Optional;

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
    }

    private void registerItems() {
        items.register(new ItemDefinition(
                "stimpak_salve",
                "Ungüento Purificador",
                ItemCategory.CONSUMABLE,
                AssetId.of("item:stimpak_salve"),
                0.5,
                5,
                Optional.empty(),
                ItemEffect.consumable(35, 10, 25)
        ));
        items.register(new ItemDefinition(
                "ration_pack",
                "Ración de Ceniza",
                ItemCategory.CONSUMABLE,
                AssetId.of("item:ration_pack"),
                0.8,
                5,
                Optional.empty(),
                ItemEffect.consumable(15, 45, 0)
        ));
        items.register(new ItemDefinition(
                "relic_blade",
                "Hoja Rúnica Templada",
                ItemCategory.WEAPON,
                AssetId.of("item:relic_blade"),
                3.2,
                1,
                Optional.of(EquipmentSlot.MAIN_HAND),
                ItemEffect.equipment(12, 0)
        ));
        items.register(new ItemDefinition(
                "warden_coat",
                "Gabardina de Guardián",
                ItemCategory.ARMOR,
                AssetId.of("item:warden_coat"),
                5.5,
                1,
                Optional.of(EquipmentSlot.BODY_ARMOR),
                ItemEffect.equipment(0, 5)
        ));
        items.register(new ItemDefinition(
                "ancient_relic_shard",
                "Fragmento de Reliquia Arcana",
                ItemCategory.QUEST,
                AssetId.of("item:ancient_relic_shard"),
                0.3,
                1,
                Optional.empty(),
                ItemEffect.none()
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
