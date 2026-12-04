package com.whatremain.javafx.ui.cutscene;

import com.whatremain.runtime.CharacterClassId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IntroCutsceneModelTest {

    @Test
    void narrativeAdaptsHeroAndSisterToChosenCharacterClass() {
        IntroCutsceneNarrative mage = IntroCutsceneNarrative.forClass(CharacterClassId.MAGE);
        IntroCutsceneNarrative paladin = IntroCutsceneNarrative.forClass(CharacterClassId.PALADIN);
        IntroCutsceneNarrative rogue = IntroCutsceneNarrative.forClass(CharacterClassId.ROGUE);

        assertEquals("player_mage", mage.heroArchetypeId());
        assertEquals("sister_mage", mage.sisterArchetypeId());
        assertTrue(mage.heroVowEs().contains("ceniza arcana"));

        assertEquals("player_paladin", paladin.heroArchetypeId());
        assertEquals("sister_paladin", paladin.sisterArchetypeId());
        assertTrue(paladin.heroVowEs().contains("juramento"));

        assertEquals("player_rogue", rogue.heroArchetypeId());
        assertEquals("sister_rogue", rogue.sisterArchetypeId());
        assertTrue(rogue.heroVowEs().contains("oscuridad"));
    }

    @Test
    void timelineAdvancesThroughAllFourDramaticBeatsAndCompletes() {
        IntroCutsceneModel model = new IntroCutsceneModel(CharacterClassId.PALADIN);
        List<String> allCues = new ArrayList<>(model.drainAudioCues());

        assertEquals(IntroCutsceneModel.Beat.CALM_BEFORE_STORM, model.currentBeat());
        assertFalse(model.isBossVisible());
        assertTrue(model.isSisterVisible());
        assertFalse(model.isObjectiveBannerVisible());

        // Advance into COLOSSUS_EMERGENCE (t ~ 3.5s)
        advanceSeconds(model, 3.5, allCues);
        assertEquals(IntroCutsceneModel.Beat.COLOSSUS_EMERGENCE, model.currentBeat());
        assertTrue(model.isBossVisible());
        assertTrue(model.getRiftIntensity() > 0.5);
        assertTrue(model.getCameraShake() > 0.0);

        // Advance into ABDUCTION_DESCENT (t ~ 7.5s)
        double sisterStartX = model.getSisterX();
        advanceSeconds(model, 4.0, allCues);
        assertEquals(IntroCutsceneModel.Beat.ABDUCTION_DESCENT, model.currentBeat());
        assertTrue(model.getSisterX() > sisterStartX, "Boss should drag sister toward the rift");

        // Advance into VOW_AND_FADE and complete (t >= 12.0s)
        advanceSeconds(model, 5.0, allCues);
        assertTrue(model.isFinished());
        assertFalse(model.wasSkipped());
        assertTrue(model.isObjectiveBannerVisible());
        assertFalse(model.isSisterVisible());
        assertFalse(model.isBossVisible());

        assertTrue(allCues.contains("bgm:ash_ruins_intro"));
        assertTrue(allCues.contains("sfx:archon_roar"));
        assertTrue(allCues.contains("sfx:portal_vortex"));
        assertTrue(allCues.contains("sfx:portal_seal"));
    }

    @Test
    void skipImmediatelyFinishesCutsceneAndIsIdempotent() {
        IntroCutsceneModel model = new IntroCutsceneModel(CharacterClassId.ROGUE);
        model.update(1.0);
        model.drainAudioCues();

        assertTrue(model.requestSkip());
        assertTrue(model.isFinished());
        assertTrue(model.wasSkipped());
        assertTrue(model.drainAudioCues().contains("sfx:ui_skip"));

        // Second skip request is safely ignored
        assertFalse(model.requestSkip());
    }

    private static void advanceSeconds(IntroCutsceneModel model, double seconds, List<String> cueSink) {
        int steps = (int) Math.ceil(seconds / 0.05);
        for (int i = 0; i < steps; i++) {
            model.update(0.05);
            cueSink.addAll(model.drainAudioCues());
        }
    }
}
