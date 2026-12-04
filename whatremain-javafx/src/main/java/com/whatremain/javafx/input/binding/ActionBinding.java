package com.whatremain.javafx.input.binding;

import java.util.Locale;
import java.util.Objects;

/**
 * Immutable pairing of a {@link ControlAction} with its assigned primary keyboard key token
 * (matching {@code javafx.scene.input.KeyCode#name()}) and {@link GamepadButton}.
 */
public record ActionBinding(
        ControlAction action,
        String primaryKey,
        GamepadButton gamepadButton
) {

    public ActionBinding {
        Objects.requireNonNull(action, "action");
        primaryKey = normalizeKeyToken(primaryKey, action.defaultKey());
        Objects.requireNonNull(gamepadButton, "gamepadButton");
    }

    public static ActionBinding defaultFor(ControlAction action) {
        return new ActionBinding(action, action.defaultKey(), action.defaultGamepadButton());
    }

    public ActionBinding withKey(String newKey) {
        return new ActionBinding(action, newKey, gamepadButton);
    }

    public ActionBinding withGamepadButton(GamepadButton newButton) {
        return new ActionBinding(action, primaryKey, newButton);
    }

    public String formattedKeyEs() {
        return formatKeyTokenEs(primaryKey);
    }

    public String formattedGamepadEs() {
        return gamepadButton.displayNameEs();
    }

    public static String normalizeKeyToken(String rawKey, String fallback) {
        if (rawKey == null || rawKey.isBlank()) {
            return fallback;
        }
        return rawKey.trim().toUpperCase(Locale.ROOT);
    }

    public static String formatKeyTokenEs(String keyToken) {
        if (keyToken == null || keyToken.isBlank()) {
            return "—";
        }
        String norm = keyToken.trim().toUpperCase(Locale.ROOT);
        if (norm.startsWith("DIGIT") && norm.length() == 6) {
            return norm.substring(5);
        }
        if (norm.startsWith("NUMPAD") && norm.length() == 7) {
            return "Num " + norm.substring(6);
        }
        return switch (norm) {
            case "SPACE" -> "Espacio";
            case "ESCAPE" -> "Esc";
            case "ENTER" -> "Enter";
            case "BACK_SPACE" -> "Retroceso";
            case "TAB" -> "Tab";
            case "SHIFT" -> "Mayús";
            case "CONTROL" -> "Ctrl";
            case "ALT" -> "Alt";
            case "UP" -> "Flecha ↑";
            case "DOWN" -> "Flecha ↓";
            case "LEFT" -> "Flecha ←";
            case "RIGHT" -> "Flecha →";
            default -> norm;
        };
    }
}
