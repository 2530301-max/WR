package com.whatremain.javafx.ui.screens;

import com.whatremain.javafx.input.binding.GamepadButton;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;

/**
 * Contract for a full-screen ARPG view operable 100% via keyboard and gamepad without requiring a mouse.
 */
public interface NavigableArpgScreen {

    Region getRoot();

    default void onShow() {
    }

    default void onHide() {
    }

    boolean handleKeyPressed(KeyEvent event);

    boolean handleGamepadButton(GamepadButton button);
}
