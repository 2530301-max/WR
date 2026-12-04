package com.whatremain.javafx.ui.screens;

import com.whatremain.javafx.input.binding.GamepadButton;
import com.whatremain.runtime.CharacterClassId;
import com.whatremain.runtime.GameSession;
import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.CharacterClassView;
import com.whatremain.runtime.snapshot.FacingDirection;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CharacterSelectionModelTest {

    @Test
    void supportsMouseFreeBrowsingRotationPreviewAndConfirmationForThreeClasses() {
        List<CharacterClassView> classes = GameSession.availableClasses();
        assertEquals(3, classes.size());

        CharacterSelectionModel model = new CharacterSelectionModel(classes);
        assertEquals(CharacterClassId.MAGE, model.selectedClassId());
        assertEquals(CharacterSelectionModel.FocusZone.CLASS_CARDS, model.getFocusZone());
        assertEquals(FacingDirection.SE, model.getPreviewFacing());

        // Navigate RIGHT to Paladin, then Rogue, then wrap back to Mage
        AtomicBoolean backCalled = new AtomicBoolean(false);
        assertFalse(model.handleNavInput(UiNavInput.RIGHT, () -> backCalled.set(true)));
        assertEquals(CharacterClassId.PALADIN, model.selectedClassId());
        assertFalse(model.handleNavInput(UiNavInput.RIGHT, () -> backCalled.set(true)));
        assertEquals(CharacterClassId.ROGUE, model.selectedClassId());

        // Rotate preview 8 directions via RB / LB
        FacingDirection initialFacing = model.getPreviewFacing();
        model.handleNavInput(UiNavInput.fromGamepad(GamepadButton.RB).orElseThrow(), null);
        assertTrue(model.getPreviewFacing() != initialFacing);
        model.handleNavInput(UiNavInput.fromGamepad(GamepadButton.LB).orElseThrow(), null);
        assertEquals(initialFacing, model.getPreviewFacing());

        // Trigger skill preview via Botón X / F
        assertFalse(model.isSkillPreviewActive());
        model.handleNavInput(UiNavInput.fromGamepad(GamepadButton.WEST_X).orElseThrow(), null);
        assertTrue(model.isSkillPreviewActive());
        assertEquals(ActionState.ATTACKING, model.currentPreviewActionState());
        for (int i = 0; i < 45; i++) {
            model.advancePreviewTick();
        }
        assertFalse(model.isSkillPreviewActive());
        assertEquals(ActionState.MOVING, model.currentPreviewActionState());

        // Confirm from card moves focus to CONFIRM_BUTTON; second Confirm launches the chosen class
        assertFalse(model.handleNavInput(UiNavInput.CONFIRM, null));
        assertEquals(CharacterSelectionModel.FocusZone.CONFIRM_BUTTON, model.getFocusZone());
        assertTrue(model.handleNavInput(UiNavInput.CONFIRM, null));
        assertEquals(CharacterClassId.ROGUE, model.selectedClassId());
        assertFalse(backCalled.get());

        // Cancel from CONFIRM_BUTTON returns to CLASS_CARDS; Cancel from CLASS_CARDS triggers back callback
        assertFalse(model.handleNavInput(UiNavInput.CANCEL, () -> backCalled.set(true)));
        assertEquals(CharacterSelectionModel.FocusZone.CLASS_CARDS, model.getFocusZone());
        assertFalse(backCalled.get());
        assertFalse(model.handleNavInput(UiNavInput.CANCEL, () -> backCalled.set(true)));
        assertTrue(backCalled.get());
    }
}
