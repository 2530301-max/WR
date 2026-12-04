package com.whatremain.javafx.input.binding;

/**
 * Remappable gameplay and system actions in <b>WhatRemain</b>, centralized with Spanish UI labels,
 * logical categories, and conflict-free default keyboard + gamepad bindings.
 */
public enum ControlAction {
    MOVE_UP("Mover al Norte", "Movimiento", "W", GamepadButton.DPAD_UP),
    MOVE_DOWN("Mover al Sur", "Movimiento", "S", GamepadButton.DPAD_DOWN),
    MOVE_LEFT("Mover al Oeste", "Movimiento", "A", GamepadButton.DPAD_LEFT),
    MOVE_RIGHT("Mover al Este", "Movimiento", "D", GamepadButton.DPAD_RIGHT),
    USE_CLASS_ABILITY("Habilidad inicial de clase", "Combate", "F", GamepadButton.WEST_X),
    INTERACT_CONFIRM("Interactuar / Atacar cercano", "Combate", "E", GamepadButton.SOUTH_A),
    CENTER_CAMERA("Centrar cámara en el héroe", "Cámara", "SPACE", GamepadButton.NORTH_Y),
    QUICK_SLOT_1("Ranura rápida 1", "Inventario", "DIGIT1", GamepadButton.LB),
    QUICK_SLOT_2("Ranura rápida 2", "Inventario", "DIGIT2", GamepadButton.RB),
    QUICK_SLOT_3("Ranura rápida 3", "Inventario", "DIGIT3", GamepadButton.LT),
    QUICK_SLOT_4("Ranura rápida 4", "Inventario", "DIGIT4", GamepadButton.RT),
    PAUSE_MENU("Pausar / Guardar y Menú", "Sistema", "ESCAPE", GamepadButton.START),
    RELOAD_ASSETS("Recargar assets en vivo", "Sistema", "F5", GamepadButton.BACK);

    private final String displayNameEs;
    private final String categoryEs;
    private final String defaultKey;
    private final GamepadButton defaultGamepadButton;

    ControlAction(
            String displayNameEs,
            String categoryEs,
            String defaultKey,
            GamepadButton defaultGamepadButton) {
        this.displayNameEs = displayNameEs;
        this.categoryEs = categoryEs;
        this.defaultKey = defaultKey;
        this.defaultGamepadButton = defaultGamepadButton;
    }

    public String displayNameEs() {
        return displayNameEs;
    }

    public String categoryEs() {
        return categoryEs;
    }

    public String defaultKey() {
        return defaultKey;
    }

    public GamepadButton defaultGamepadButton() {
        return defaultGamepadButton;
    }
}
