package com.whatremain.runtime;

import com.whatremain.combat.damage.DamageType;
import com.whatremain.combat.damage.ResistanceProfile;
import com.whatremain.runtime.snapshot.CharacterClassView;
import com.whatremain.runtime.snapshot.CharacterStatsBarView;
import com.whatremain.runtime.snapshot.StartingSkillView;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Centralized, easily modifiable configuration table for playable ARPG classes in WhatRemain.
 * Modify the constants in {@link #buildEntries()} to tune base attributes, UI bars, or skills.
 */
public final class CharacterClassCatalog {

    /**
     * Full mechanical specification paired with the outbound UI read-model {@link CharacterClassView}.
     */
    public record ClassSpecification(
            CharacterClassView view,
            int baseAttackDamage,
            DamageType primaryDamageType,
            double attackRange,
            double attackCooldownSeconds,
            double critChance,
            double critMultiplier,
            int armorPenetration,
            ResistanceProfile resistances,
            double maxCarryWeight,
            List<String> startingEquippedItemIds,
            Map<String, Integer> startingInventoryItems
    ) {
    }

    private static final Map<CharacterClassId, ClassSpecification> BY_ID = buildEntries();
    private static final List<CharacterClassView> ORDERED_VIEWS = List.of(
            BY_ID.get(CharacterClassId.MAGE).view(),
            BY_ID.get(CharacterClassId.PALADIN).view(),
            BY_ID.get(CharacterClassId.ROGUE).view()
    );

    private CharacterClassCatalog() {
    }

    public static List<CharacterClassView> availableClasses() {
        return ORDERED_VIEWS;
    }

    public static ClassSpecification specificationFor(CharacterClassId classId) {
        Objects.requireNonNull(classId, "classId");
        ClassSpecification spec = BY_ID.get(classId);
        if (spec == null) {
            throw new IllegalArgumentException("Unsupported CharacterClassId: " + classId);
        }
        return spec;
    }

    private static Map<CharacterClassId, ClassSpecification> buildEntries() {
        EnumMap<CharacterClassId, ClassSpecification> map = new EnumMap<>(CharacterClassId.class);

        // 1. MAGO — Ranged arcane devastation & AoE control (only magical items, vigor-channeled)
        CharacterClassView mageView = new CharacterClassView(
                CharacterClassId.MAGE,
                "player_mage",
                "Mago",
                "Daño mágico a distancia y control de área",
                "Erudito de los sellos rotos que canaliza la ceniza rúnica del cataclismo. Solo usa artefactos y objetos mágicos alimentados por su vigor.",
                new CharacterStatsBarView(45, 25, 95, 35, 55, 65),
                new StartingSkillView(
                        "arcane_ash_nova",
                        "Nova de Ceniza Arcana",
                        "Libera una onda expansiva de plaga arcana alrededor del mago que inflige alto daño mágico a todos los enemigos cercanos.",
                        4.5,
                        25
                ),
                85,
                120,
                4.0,
                List.of(
                        "Arma: Báculo de Ceniza Rúnica (+10 Atq, 8 Vigor/ataque)",
                        "Mano izq.: Grimorio del Sello Roto (+6 Atq, +2 Arm, 4 Vigor)",
                        "Armadura: Túnica del Tejehilos (+2 Atq, +3 Arm)",
                        "Objetos: Orbe de Descarga Arcana, Pergamino de Égida, Vial de Éter"
                )
        );
        Map<String, Integer> mageItems = new LinkedHashMap<>();
        mageItems.put("mage_ether_phial", 2);
        mageItems.put("mage_arcane_orb", 2);
        mageItems.put("mage_ward_scroll", 1);
        map.put(CharacterClassId.MAGE, new ClassSpecification(
                mageView,
                14,
                DamageType.ARCANE_BLIGHT,
                4.25,
                0.75,
                0.22,
                1.65,
                0,
                new ResistanceProfile(1, Map.of(
                        DamageType.PHYSICAL, 0.05,
                        DamageType.ARCANE_BLIGHT, 0.40,
                        DamageType.RADIATION, 0.30,
                        DamageType.FIRE, 0.25
                )),
                30.0,
                List.of("mage_ash_staff", "mage_runic_grimoire", "mage_arcane_robe"),
                Map.copyOf(mageItems)
        ));

        // 2. PALADÍN — Frontline melee tank, sanctity & corruption purge
        CharacterClassView paladinView = new CharacterClassView(
                CharacterClassId.PALADIN,
                "player_paladin",
                "Paladín",
                "Combate cuerpo a cuerpo, defensa y apoyo",
                "Guardián juramentado del Bastión Ceniza, revestido en placas consagradas capaces de resistir embestidas brutales y purgar la corrupción.",
                new CharacterStatsBarView(90, 75, 55, 95, 40, 35),
                new StartingSkillView(
                        "consecrated_aegis",
                        "Égida Consagrada",
                        "Golpea a los enemigos adyacentes con fuerza sagrada mientras restaura salud vital y purifica puntos de corrupción.",
                        5.0,
                        22
                ),
                135,
                95,
                3.8,
                List.of(
                        "Arma: Maza Juramentada del Bastión (+11 Atq, 5 Vigor)",
                        "Mano izq.: Escudo de Égida Consagrada (+2 Atq, +6 Arm)",
                        "Armadura: Coraza de Placas Consagradas (+7 Arm)",
                        "Objetos: Sello Purificador del Juramento, Ungüentos, Ración"
                )
        );
        Map<String, Integer> paladinItems = new LinkedHashMap<>();
        paladinItems.put("paladin_sanctified_seal", 2);
        paladinItems.put("stimpak_salve", 2);
        paladinItems.put("ration_pack", 1);
        map.put(CharacterClassId.PALADIN, new ClassSpecification(
                paladinView,
                15,
                DamageType.PHYSICAL,
                1.80,
                0.70,
                0.15,
                1.50,
                2,
                new ResistanceProfile(6, Map.of(
                        DamageType.PHYSICAL, 0.25,
                        DamageType.ARCANE_BLIGHT, 0.25,
                        DamageType.RADIATION, 0.25,
                        DamageType.FIRE, 0.15
                )),
                45.0,
                List.of("paladin_sun_mace", "paladin_aegis_shield", "paladin_bastion_plate"),
                Map.copyOf(paladinItems)
        ));

        // 3. LADRÓN — High mobility, precision strikes & lethal criticals
        CharacterClassView rogueView = new CharacterClassView(
                CharacterClassId.ROGUE,
                "player_rogue",
                "Ladrón",
                "Sigilo, agilidad y ataques rápidos críticos",
                "Acechador letal de las ruinas que combina velocidad extrema, hojas gemelas y golpes precisos sobre los puntos vitales del enemigo.",
                new CharacterStatsBarView(60, 80, 30, 45, 95, 95),
                new StartingSkillView(
                        "shadow_step_strike",
                        "Paso Sombrío",
                        "Se desliza instantáneamente junto al enemigo hostil más cercano y ejecuta una cuchillada crítica garantizada.",
                        3.5,
                        18
                ),
                95,
                115,
                4.9,
                List.of(
                        "Arma: Hojas Gemelas de Sombra (+9 Atq, 3 Vigor)",
                        "Mano izq.: Daga de Parada Silenciosa (+5 Atq, +2 Arm, 2 Vigor)",
                        "Armadura: Capa de Acechador Cenizo (+2 Atq, +4 Arm)",
                        "Objetos: Vial de Bruma Sombría, Raciones, Ungüento"
                )
        );
        Map<String, Integer> rogueItems = new LinkedHashMap<>();
        rogueItems.put("rogue_smoke_vial", 2);
        rogueItems.put("ration_pack", 2);
        rogueItems.put("stimpak_salve", 1);
        map.put(CharacterClassId.ROGUE, new ClassSpecification(
                rogueView,
                12,
                DamageType.PHYSICAL,
                1.75,
                0.45,
                0.40,
                1.90,
                4,
                new ResistanceProfile(2, Map.of(
                        DamageType.PHYSICAL, 0.12,
                        DamageType.ARCANE_BLIGHT, 0.15,
                        DamageType.RADIATION, 0.15
                )),
                35.0,
                List.of("rogue_twin_daggers", "rogue_parry_dirk", "rogue_shadow_cloak"),
                Map.copyOf(rogueItems)
        ));

        return Map.copyOf(map);
    }
}
