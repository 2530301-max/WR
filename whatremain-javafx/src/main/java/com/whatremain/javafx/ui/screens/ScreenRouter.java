package com.whatremain.javafx.ui.screens;

import com.whatremain.javafx.input.binding.GamepadButton;
import javafx.scene.Scene;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import java.util.Objects;

/**
 * Coordinates transitions between {@link NavigableArpgScreen} views (Main Menu, Controls Configuration,
 * Character Selection) and the live isometric gameplay viewport within a single {@link Scene}.
 */
public final class ScreenRouter {

    private final StackPane rootContainer;
    private NavigableArpgScreen activeMenuScreen;
    private Region gameplayView;

    public ScreenRouter(StackPane rootContainer, Scene scene) {
        this.rootContainer = Objects.requireNonNull(rootContainer, "rootContainer");
        Objects.requireNonNull(scene, "scene");

        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (activeMenuScreen != null) {
                if (activeMenuScreen.handleKeyPressed(event)) {
                    event.consume();
                }
            }
        });
    }

    public void showScreen(NavigableArpgScreen screen) {
        Objects.requireNonNull(screen, "screen");
        if (activeMenuScreen != null) {
            activeMenuScreen.onHide();
        }
        activeMenuScreen = screen;
        rootContainer.getChildren().setAll(screen.getRoot());
        screen.onShow();
    }

    public void showGameplay(Region gameplayNode) {
        Objects.requireNonNull(gameplayNode, "gameplayNode");
        if (activeMenuScreen != null) {
            activeMenuScreen.onHide();
            activeMenuScreen = null;
        }
        this.gameplayView = gameplayNode;
        rootContainer.getChildren().setAll(gameplayNode);
    }

    public boolean isInMenu() {
        return activeMenuScreen != null;
    }

    public NavigableArpgScreen getActiveMenuScreen() {
        return activeMenuScreen;
    }

    public Region getGameplayView() {
        return gameplayView;
    }

    /**
     * Dispatches a physical or simulated {@link GamepadButton} press to the currently active menu screen.
     */
    public boolean dispatchGamepadButton(GamepadButton button) {
        if (activeMenuScreen != null) {
            return activeMenuScreen.handleGamepadButton(button);
        }
        return false;
    }
}
