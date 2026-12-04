package com.whatremain.javafx.input.binding;

/**
 * Standard controller / gamepad buttons supported across menus and isometric gameplay,
 * with readable Spanish labels combining Xbox and PlayStation conventions.
 */
public enum GamepadButton {
    SOUTH_A("Botón A / Cruz"),
    EAST_B("Botón B / Círculo"),
    WEST_X("Botón X / Cuadrado"),
    NORTH_Y("Botón Y / Triángulo"),
    LB("LB / L1"),
    RB("RB / R1"),
    LT("LT / L2"),
    RT("RT / R2"),
    DPAD_UP("Cruceta ↑"),
    DPAD_DOWN("Cruceta ↓"),
    DPAD_LEFT("Cruceta ←"),
    DPAD_RIGHT("Cruceta →"),
    START("Start / Opciones"),
    BACK("Back / Vista");

    private final String displayNameEs;

    GamepadButton(String displayNameEs) {
        this.displayNameEs = displayNameEs;
    }

    public String displayNameEs() {
        return displayNameEs;
    }
}
