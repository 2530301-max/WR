package com.whatremain.javafx.input.binding;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure-Java mutable control profile managing keyboard and gamepad bindings across all {@link ControlAction}s.
 *
 * <p>Enforces duplicate-free bindings by detecting conflicts prior to assignment and supporting explicit
 * atomic swaps ({@link #resolveConflictBySwapping(BindingConflict)}) and factory resets ({@link #restoreDefaults()}).
 */
public final class ControlBindingsProfile {

    private final EnumMap<ControlAction, ActionBinding> bindings = new EnumMap<>(ControlAction.class);

    public ControlBindingsProfile() {
        restoreDefaults();
    }

    public static ControlBindingsProfile createDefault() {
        return new ControlBindingsProfile();
    }

    public ControlBindingsProfile copy() {
        ControlBindingsProfile clone = new ControlBindingsProfile();
        clone.copyFrom(this);
        return clone;
    }

    public void copyFrom(ControlBindingsProfile other) {
        Objects.requireNonNull(other, "other");
        for (ControlAction action : ControlAction.values()) {
            this.bindings.put(action, other.get(action));
        }
    }

    public void restoreDefaults() {
        for (ControlAction action : ControlAction.values()) {
            bindings.put(action, ActionBinding.defaultFor(action));
        }
    }

    public ActionBinding get(ControlAction action) {
        Objects.requireNonNull(action, "action");
        return bindings.getOrDefault(action, ActionBinding.defaultFor(action));
    }

    public Collection<ActionBinding> allBindings() {
        return Collections.unmodifiableCollection(bindings.values());
    }

    public Optional<ControlAction> findActionForKey(String keyToken) {
        if (keyToken == null || keyToken.isBlank()) {
            return Optional.empty();
        }
        String norm = keyToken.trim().toUpperCase(Locale.ROOT);
        for (Map.Entry<ControlAction, ActionBinding> entry : bindings.entrySet()) {
            if (entry.getValue().primaryKey().equals(norm)) {
                return Optional.of(entry.getKey());
            }
        }
        return Optional.empty();
    }

    public Optional<ControlAction> findActionForGamepad(GamepadButton button) {
        if (button == null) {
            return Optional.empty();
        }
        for (Map.Entry<ControlAction, ActionBinding> entry : bindings.entrySet()) {
            if (entry.getValue().gamepadButton() == button) {
                return Optional.of(entry.getKey());
            }
        }
        return Optional.empty();
    }

    public Optional<BindingConflict> findKeyConflict(ControlAction targetAction, String candidateKey) {
        Objects.requireNonNull(targetAction, "targetAction");
        String norm = ActionBinding.normalizeKeyToken(candidateKey, "");
        if (norm.isEmpty()) {
            return Optional.empty();
        }
        for (Map.Entry<ControlAction, ActionBinding> entry : bindings.entrySet()) {
            if (entry.getKey() != targetAction && entry.getValue().primaryKey().equals(norm)) {
                return Optional.of(BindingConflict.forKeyboard(targetAction, entry.getKey(), norm));
            }
        }
        return Optional.empty();
    }

    public Optional<BindingConflict> findGamepadConflict(
            ControlAction targetAction, GamepadButton candidateButton) {
        Objects.requireNonNull(targetAction, "targetAction");
        Objects.requireNonNull(candidateButton, "candidateButton");
        for (Map.Entry<ControlAction, ActionBinding> entry : bindings.entrySet()) {
            if (entry.getKey() != targetAction && entry.getValue().gamepadButton() == candidateButton) {
                return Optional.of(BindingConflict.forGamepad(targetAction, entry.getKey(), candidateButton));
            }
        }
        return Optional.empty();
    }

    /**
     * Attempts to bind {@code candidateKey} to {@code targetAction}.
     * If free (or already bound to {@code targetAction}), updates the binding immediately and returns empty.
     * Otherwise leaves bindings untouched and returns the detected {@link BindingConflict}.
     */
    public Optional<BindingConflict> tryBindKey(ControlAction targetAction, String candidateKey) {
        Objects.requireNonNull(targetAction, "targetAction");
        String norm = ActionBinding.normalizeKeyToken(candidateKey, "");
        if (norm.isEmpty()) {
            return Optional.empty();
        }
        Optional<BindingConflict> conflict = findKeyConflict(targetAction, norm);
        if (conflict.isPresent()) {
            return conflict;
        }
        bindings.put(targetAction, get(targetAction).withKey(norm));
        return Optional.empty();
    }

    /**
     * Attempts to bind {@code candidateButton} to {@code targetAction}.
     * If free, updates immediately and returns empty; otherwise leaves bindings untouched and returns conflict.
     */
    public Optional<BindingConflict> tryBindGamepad(
            ControlAction targetAction, GamepadButton candidateButton) {
        Objects.requireNonNull(targetAction, "targetAction");
        Objects.requireNonNull(candidateButton, "candidateButton");
        Optional<BindingConflict> conflict = findGamepadConflict(targetAction, candidateButton);
        if (conflict.isPresent()) {
            return conflict;
        }
        bindings.put(targetAction, get(targetAction).withGamepadButton(candidateButton));
        return Optional.empty();
    }

    /**
     * Resolves a {@link BindingConflict} by atomically swapping the conflicting key or gamepad button
     * between {@code targetAction} and {@code conflictingAction}.
     */
    public void resolveConflictBySwapping(BindingConflict conflict) {
        Objects.requireNonNull(conflict, "conflict");
        ActionBinding targetPrev = get(conflict.targetAction());
        ActionBinding otherPrev = get(conflict.conflictingAction());

        if (conflict.channel() == BindingConflict.Channel.KEYBOARD) {
            String desiredKey = ActionBinding.normalizeKeyToken(conflict.candidateKey(), otherPrev.primaryKey());
            bindings.put(conflict.targetAction(), targetPrev.withKey(desiredKey));
            bindings.put(conflict.conflictingAction(), otherPrev.withKey(targetPrev.primaryKey()));
        } else {
            GamepadButton desiredBtn = conflict.candidateGamepadButton() != null
                    ? conflict.candidateGamepadButton()
                    : otherPrev.gamepadButton();
            bindings.put(conflict.targetAction(), targetPrev.withGamepadButton(desiredBtn));
            bindings.put(conflict.conflictingAction(), otherPrev.withGamepadButton(targetPrev.gamepadButton()));
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ControlBindingsProfile that)) {
            return false;
        }
        return Objects.equals(this.bindings, that.bindings);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(bindings);
    }
}
