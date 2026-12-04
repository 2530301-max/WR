package com.whatremain.javafx.ui.cutscene;

import com.whatremain.runtime.CharacterClassId;

import java.util.Objects;

/**
 * Class-adapted narrative profile for the Golden Treasure Hall confrontation with Herebos Fiel.
 * Ensures the dialogue references to sister Lyra and the hero's weapon match the chosen class
 * and cuts Herebos off mid-sentence as the protagonist lunges to attack.
 */
public record HerebosCutsceneNarrative(
        CharacterClassId classId,
        String heroArchetypeId,
        String heroDisplayName,
        String entranceCaptionEs,
        String herebosInterruptedSpeechEs,
        String heroAttackShoutEs
) {

    public static HerebosCutsceneNarrative forClass(CharacterClassId classId) {
        Objects.requireNonNull(classId, "classId");
        return switch (classId) {
            case MAGE -> new HerebosCutsceneNarrative(
                    CharacterClassId.MAGE,
                    "player_mage",
                    "Mago",
                    "Tras los portones dorados se abre una sala resplandeciente, colmada de tesoros y reliquias antiguas...",
                    "«Has cruzado la Ciudadela con maestría, hechicero. Escúchame: el sacrificio de tu hermana Lyra, "
                            + "la aprendiz rúnica, despertará el sello y traerá cambios para bien a este—»",
                    "«¡Silencio, siervo! ¡Mi báculo responderá por Lyra!»"
            );
            case PALADIN -> new HerebosCutsceneNarrative(
                    CharacterClassId.PALADIN,
                    "player_paladin",
                    "Paladín",
                    "Tras los portones dorados se abre una sala resplandeciente, colmada de tesoros y reliquias antiguas...",
                    "«Tus hazañas retumban en la Ciudadela, paladín. Comprende: el sacrificio de tu hermana Lyra, "
                            + "la novicia del bastión, purificará este mundo y traerá cambios para bien a—»",
                    "«¡No profanes el nombre de Lyra! ¡Mi espada dictará sentencia!»"
            );
            case ROGUE -> new HerebosCutsceneNarrative(
                    CharacterClassId.ROGUE,
                    "player_rogue",
                    "Ladrón",
                    "Tras los portones dorados se abre una sala resplandeciente, colmada de tesoros y reliquias antiguas...",
                    "«Sobreviviste donde nadie más pudo, acechador. Atiende: el sacrificio de tu hermana Lyra, "
                            + "la vigía de ceniza, restaurará el equilibrio y traerá cambios para bien—»",
                    "«¡Guarda tus sermones para la tumba! ¡Prueba mis dagas!»"
            );
        };
    }
}
