package com.whatremain.javafx.ui.cutscene;

import com.whatremain.runtime.CharacterClassId;
import com.whatremain.runtime.snapshot.ActionState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HerebosCutsceneModelTest {

    @Test
    void herebosSpeechAdaptsToClassAndIsCutOffMidSentenceBeforeCompletion() {
        HerebosCutsceneNarrative mage = HerebosCutsceneNarrative.forClass(CharacterClassId.MAGE);
        HerebosCutsceneNarrative paladin = HerebosCutsceneNarrative.forClass(CharacterClassId.PALADIN);
        HerebosCutsceneNarrative rogue = HerebosCutsceneNarrative.forClass(CharacterClassId.ROGUE);

        assertTrue(mage.herebosInterruptedSpeechEs().contains("aprendiz rúnica"));
        assertTrue(mage.herebosInterruptedSpeechEs().endsWith("—»"));
        assertTrue(mage.heroAttackShoutEs().contains("báculo"));

        assertTrue(paladin.herebosInterruptedSpeechEs().contains("novicia del bastión"));
        assertTrue(paladin.herebosInterruptedSpeechEs().endsWith("—»"));
        assertTrue(paladin.heroAttackShoutEs().contains("espada"));

        assertTrue(rogue.herebosInterruptedSpeechEs().contains("vigía de ceniza"));
        assertTrue(rogue.herebosInterruptedSpeechEs().endsWith("—»"));
        assertTrue(rogue.heroAttackShoutEs().contains("daga"));
    }

    @Test
    void cutsceneInterruptsPersuasionWithProtagonistLungeIntoCombat() {
        HerebosCutsceneModel model = new HerebosCutsceneModel(CharacterClassId.PALADIN);
        List<String> cues = new ArrayList<>(model.drainAudioCues());

        assertEquals(HerebosCutsceneModel.Beat.GOLDEN_ARRIVAL, model.currentBeat());
        assertFalse(model.isCombatAlertVisible());

        // Advance into INTERRUPTED_PERSUASION (t ~ 3.5s)
        advance(model, 3.5, cues);
        assertEquals(HerebosCutsceneModel.Beat.INTERRUPTED_PERSUASION, model.currentBeat());
        assertTrue(model.currentSubtitleText().endsWith("—»"));

        // Advance into PROTAGONIST_LUNGE (t ~ 6.6s) -> Hero lunges in ATTACKING posture
        double heroXBeforeLunge = model.getHeroX();
        advance(model, 3.1, cues);
        assertEquals(HerebosCutsceneModel.Beat.PROTAGONIST_LUNGE, model.currentBeat());
        assertEquals(ActionState.ATTACKING, model.getHeroState());
        assertTrue(model.isCombatAlertVisible());
        assertTrue(model.getHeroX() > heroXBeforeLunge);

        // Complete cutscene -> transitions into live combat
        advance(model, 2.0, cues);
        assertTrue(model.isFinished());
        assertTrue(cues.contains("bgm:golden_treasury_hall"));
        assertTrue(cues.contains("sfx:herebos_persuasion"));
        assertTrue(cues.contains("sfx:hero_lunge_combat"));
    }

    @Test
    void attackNowSkipImmediatelyTransitionsToCombat() {
        HerebosCutsceneModel model = new HerebosCutsceneModel(CharacterClassId.MAGE);
        model.update(2.8);
        model.drainAudioCues();

        assertTrue(model.requestSkip());
        assertTrue(model.isFinished());
        assertTrue(model.wasSkipped());
        assertTrue(model.drainAudioCues().contains("sfx:hero_lunge_combat"));
        assertFalse(model.requestSkip());
    }

    private static void advance(HerebosCutsceneModel model, double seconds, List<String> cueSink) {
        int steps = (int) Math.ceil(seconds / 0.05);
        for (int i = 0; i < steps; i++) {
            model.update(0.05);
            cueSink.addAll(model.drainAudioCues());
        }
    }
}
