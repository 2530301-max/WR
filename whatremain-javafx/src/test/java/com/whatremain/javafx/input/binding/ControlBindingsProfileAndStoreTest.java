package com.whatremain.javafx.input.binding;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ControlBindingsProfileAndStoreTest {

    @Test
    void defaultProfileHasZeroKeyboardAndGamepadConflicts() {
        ControlBindingsProfile profile = ControlBindingsProfile.createDefault();
        Set<String> keys = new HashSet<>();
        Set<GamepadButton> buttons = new HashSet<>();

        for (ControlAction action : ControlAction.values()) {
            ActionBinding binding = profile.get(action);
            assertTrue(keys.add(binding.primaryKey()), "Duplicate default key: " + binding.primaryKey());
            assertTrue(buttons.add(binding.gamepadButton()), "Duplicate default button: " + binding.gamepadButton());
        }
    }

    @Test
    void detectsConflictAndResolvesViaAtomicSwapAndRestoreDefaults() {
        ControlBindingsProfile profile = ControlBindingsProfile.createDefault();

        // Free key binds immediately without conflict
        assertTrue(profile.tryBindKey(ControlAction.USE_CLASS_ABILITY, "Q").isEmpty());
        assertEquals("Q", profile.get(ControlAction.USE_CLASS_ABILITY).primaryKey());

        // Binding 'W' (owned by MOVE_UP) reports a conflict without mutating bindings
        Optional<BindingConflict> conflictOpt = profile.tryBindKey(ControlAction.USE_CLASS_ABILITY, "W");
        assertTrue(conflictOpt.isPresent());
        BindingConflict conflict = conflictOpt.get();
        assertEquals(ControlAction.USE_CLASS_ABILITY, conflict.targetAction());
        assertEquals(ControlAction.MOVE_UP, conflict.conflictingAction());
        assertEquals(BindingConflict.Channel.KEYBOARD, conflict.channel());
        assertEquals("Q", profile.get(ControlAction.USE_CLASS_ABILITY).primaryKey());
        assertEquals("W", profile.get(ControlAction.MOVE_UP).primaryKey());

        // Swapping exchanges Q <-> W cleanly
        profile.resolveConflictBySwapping(conflict);
        assertEquals("W", profile.get(ControlAction.USE_CLASS_ABILITY).primaryKey());
        assertEquals("Q", profile.get(ControlAction.MOVE_UP).primaryKey());

        // Gamepad conflict detection & swap
        Optional<BindingConflict> padConflictOpt =
                profile.tryBindGamepad(ControlAction.USE_CLASS_ABILITY, GamepadButton.SOUTH_A);
        assertTrue(padConflictOpt.isPresent());
        BindingConflict padConflict = padConflictOpt.get();
        assertEquals(ControlAction.INTERACT_CONFIRM, padConflict.conflictingAction());
        profile.resolveConflictBySwapping(padConflict);
        assertEquals(GamepadButton.SOUTH_A, profile.get(ControlAction.USE_CLASS_ABILITY).gamepadButton());
        assertEquals(GamepadButton.WEST_X, profile.get(ControlAction.INTERACT_CONFIRM).gamepadButton());

        // Restore defaults reverts everything
        profile.restoreDefaults();
        assertEquals(ControlBindingsProfile.createDefault(), profile);
    }

    @Test
    void storePersistsAndReloadsCustomBindings(@TempDir Path tempDir) throws IOException {
        Path configFile = tempDir.resolve("config").resolve("controls.properties");
        ControlBindingsStore store = new ControlBindingsStore(configFile);
        assertFalse(store.exists());

        ControlBindingsProfile custom = ControlBindingsProfile.createDefault();
        custom.tryBindKey(ControlAction.USE_CLASS_ABILITY, "R").ifPresent(custom::resolveConflictBySwapping);
        custom.tryBindKey(ControlAction.CENTER_CAMERA, "C").ifPresent(custom::resolveConflictBySwapping);
        custom.tryBindGamepad(ControlAction.PAUSE_MENU, GamepadButton.BACK).ifPresent(custom::resolveConflictBySwapping);

        store.save(custom);
        assertTrue(store.exists());

        ControlBindingsProfile reloaded = store.loadOrDefault();
        assertEquals(custom, reloaded);
        assertEquals("R", reloaded.get(ControlAction.USE_CLASS_ABILITY).primaryKey());
        assertEquals("C", reloaded.get(ControlAction.CENTER_CAMERA).primaryKey());
        assertEquals(GamepadButton.BACK, reloaded.get(ControlAction.PAUSE_MENU).gamepadButton());
    }
}
