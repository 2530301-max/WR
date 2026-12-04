package com.whatremain.javafx.input.binding;

import java.util.Objects;

/**
 * Describes a collision detected when attempting to assign a keyboard key or gamepad button
 * that is already bound to another {@link ControlAction}.
 */
public record BindingConflict(
        ControlAction targetAction,
        ControlAction conflictingAction,
        Channel channel,
        String candidateKey,
        GamepadButton candidateGamepadButton,
        String messageEs
) {

    public enum Channel {
        KEYBOARD,
        GAMEPAD
    }

    public BindingConflict {
        Objects.requireNonNull(targetAction, "targetAction");
        Objects.requireNonNull(conflictingAction, "conflictingAction");
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(messageEs, "messageEs");
    }

    public static BindingConflict forKeyboard(
            ControlAction targetAction,
            ControlAction conflictingAction,
            String candidateKey) {
        String keyLabel = ActionBinding.formatKeyTokenEs(candidateKey);
        String msg = "La tecla «" + keyLabel + "» ya está asignada a «"
                + conflictingAction.displayNameEs() + "». ¿Deseas intercambiarlas o cancelar?";
        return new BindingConflict(
                targetAction, conflictingAction, Channel.KEYBOARD, candidateKey, null, msg);
    }

    public static BindingConflict forGamepad(
            ControlAction targetAction,
            ControlAction conflictingAction,
            GamepadButton candidateButton) {
        String btnLabel = candidateButton.displayNameEs();
        String msg = "El botón «" + btnLabel + "» ya está asignado a «"
                + conflictingAction.displayNameEs() + "». ¿Deseas intercambiarlos o cancelar?";
        return new BindingConflict(
                targetAction, conflictingAction, Channel.GAMEPAD, null, candidateButton, msg);
    }
}
