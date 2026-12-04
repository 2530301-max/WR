package com.whatremain.javafx.ui.cutscene;

import com.whatremain.runtime.CharacterClassId;

import java.util.Objects;

/**
 * Class-adapted narrative profile for the intro abduction cutscene so the protagonist's
 * sister (Lyra) and dialogue lines align seamlessly with the chosen ARPG archetype.
 */
public record IntroCutsceneNarrative(
        CharacterClassId classId,
        String heroArchetypeId,
        String heroDisplayName,
        String sisterArchetypeId,
        String sisterDisplayName,
        String openingCaptionEs,
        String sisterCryEs,
        String heroVowEs,
        String objectiveBannerEs
) {

    public static IntroCutsceneNarrative forClass(CharacterClassId classId) {
        Objects.requireNonNull(classId, "classId");
        return switch (classId) {
            case MAGE -> new IntroCutsceneNarrative(
                    CharacterClassId.MAGE,
                    "player_mage",
                    "Mago",
                    "sister_mage",
                    "Lyra, Aprendiz Rúnica",
                    "En las ruinas exteriores, tú y tu hermana Lyra estudiabais los últimos sellos intactos...",
                    "«¡Hermano, el sello del abismo se ha quebrado! ¡No dejes que me arrastre abajo!»",
                    "«Resiste, Lyra. Aunque consuma toda mi ceniza arcana, abriré paso hasta ti.»",
                    "OBJETIVO: Desciende hasta la Ciudadela del Rey Ceniza y rescata a Lyra."
            );
            case PALADIN -> new IntroCutsceneNarrative(
                    CharacterClassId.PALADIN,
                    "player_paladin",
                    "Paladín",
                    "sister_paladin",
                    "Lyra, Novicia del Bastión",
                    "Al alba de ceniza, tú y tu hermana Lyra montabais guardia junto al santuario caído...",
                    "«¡Hermano! ¡El coloso ha profanado el altar! ¡Jura que vendrás a buscarme!»",
                    "«Por mi juramento y mi escudo: ni los muros de la Ciudadela detendrán mi paso, Lyra.»",
                    "OBJETIVO: Desciende hasta la Ciudadela del Rey Ceniza y rescata a Lyra."
            );
            case ROGUE -> new IntroCutsceneNarrative(
                    CharacterClassId.ROGUE,
                    "player_rogue",
                    "Ladrón",
                    "sister_rogue",
                    "Lyra, Vigía de Ceniza",
                    "Bajo la bruma del umbral, tú y tu hermana Lyra rastreabais un paso seguro entre escombros...",
                    "«¡Es una trampa en las sombras! ¡Cuidado con su garra, hermano!»",
                    "«Nadie desaparece en la oscuridad sin que yo siga su rastro, Lyra. Voy por ti.»",
                    "OBJETIVO: Desciende hasta la Ciudadela del Rey Ceniza y rescata a Lyra."
            );
        };
    }
}
