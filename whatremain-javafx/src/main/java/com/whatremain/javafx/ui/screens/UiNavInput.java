package com.whatremain.javafx.ui.screens;

import com.whatremain.javafx.input.binding.GamepadButton;

import java.util.Optional;

/**
 * Logical mouse-free navigation commands shared across all ARPG UI screens,
 * triggered identically by keyboard keys or {@link GamepadButton} controller inputs.
 */
public enum UiNavInput {
    UP,
    DOWN,
    LEFT,
    RIGHT,
    NEXT_FOCUS,
    PREV_FOCUS,
    ROTATE_CCW,
    ROTATE_CW,
    CONFIRM,
    CANCEL,
    SECONDARY_ACTION,
    RESTORE_DEFAULTS;

    public static Optional<UiNavInput> fromGamepad(GamepadButton button) {
        if (button == null) {
            return Optional.empty();
        }
        return Optional.of(switch (button) {
            case DPAD_UP -> UP;
            case DPAD_DOWN -> DOWN;
            case DPAD_LEFT -> LEFT;
            case DPAD_RIGHT -> RIGHT;
            case SOUTH_A -> CONFIRM;
            case EAST_B -> CANCEL;
            case WEST_X -> SECONDARY_ACTION;
            case NORTH_Y -> RESTORE_DEFAULTS;
            case LB -> ROTATE_CCW;
            case RB -> ROTATE_CW;
            case START -> CONFIRM;
            case BACK -> CANCEL;
            case LT -> PREV_FOCUS;
            case RT -> NEXT_FOCUS;
        });
    }
}
