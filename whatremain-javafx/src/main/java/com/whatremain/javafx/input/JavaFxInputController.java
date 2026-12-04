package com.whatremain.javafx.input;

import com.whatremain.javafx.input.binding.ControlAction;
import com.whatremain.javafx.input.binding.ControlBindingsProfile;
import com.whatremain.javafx.iso.Camera2D;
import com.whatremain.runtime.GameSession;
import com.whatremain.runtime.command.UseClassAbilityCommand;
import com.whatremain.runtime.snapshot.WorldSnapshot;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Binds JavaFX mouse, scroll, and keyboard events on the {@link Canvas} and {@link Scene},
 * managing purely visual camera controls (pan, zoom, follow lock) locally and delegating
 * gameplay actions to {@link InputTranslator} so only pure {@code GameCommand} records enter {@link GameSession}.
 */
public final class JavaFxInputController {

    private final Camera2D camera;
    private final InputTranslator translator;
    private final ControlBindingsProfile bindingsProfile;
    private GameSession session;
    private Runnable onReloadAssetsCallback;
    private Runnable onPauseMenuCallback;

    private final Set<KeyCode> activeKeys = EnumSet.noneOf(KeyCode.class);
    private WorldSnapshot latestSnapshot;
    private boolean gameplayActive = true;

    private double hoverScreenX = -1.0;
    private double hoverScreenY = -1.0;
    private boolean pointerInsideCanvas;

    private boolean draggingCamera;
    private double lastDragScreenX;
    private double lastDragScreenY;

    public JavaFxInputController(GameSession session, Camera2D camera) {
        this(session, camera, new InputTranslator(), ControlBindingsProfile.createDefault());
    }

    public JavaFxInputController(
            GameSession session,
            Camera2D camera,
            ControlBindingsProfile bindingsProfile) {
        this(session, camera, new InputTranslator(), bindingsProfile);
    }

    public JavaFxInputController(GameSession session, Camera2D camera, InputTranslator translator) {
        this(session, camera, translator, ControlBindingsProfile.createDefault());
    }

    public JavaFxInputController(
            GameSession session,
            Camera2D camera,
            InputTranslator translator,
            ControlBindingsProfile bindingsProfile) {
        this.session = Objects.requireNonNull(session, "session");
        this.camera = Objects.requireNonNull(camera, "camera");
        this.translator = Objects.requireNonNull(translator, "translator");
        this.bindingsProfile = Objects.requireNonNull(bindingsProfile, "bindingsProfile");
    }

    public void attach(Scene scene, Canvas worldCanvas) {
        Objects.requireNonNull(scene, "scene");
        Objects.requireNonNull(worldCanvas, "worldCanvas");

        worldCanvas.setOnMouseMoved(this::handleMouseMoved);
        worldCanvas.setOnMouseEntered(e -> {
            pointerInsideCanvas = true;
            hoverScreenX = e.getX();
            hoverScreenY = e.getY();
        });
        worldCanvas.setOnMouseExited(e -> pointerInsideCanvas = false);
        worldCanvas.setOnMousePressed(this::handleMousePressed);
        worldCanvas.setOnMouseDragged(this::handleMouseDragged);
        worldCanvas.setOnMouseReleased(this::handleMouseReleased);
        worldCanvas.setOnScroll(this::handleScroll);

        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyPressed);
        scene.addEventFilter(KeyEvent.KEY_RELEASED, this::handleKeyReleased);
    }

    public void setSession(GameSession session) {
        this.session = Objects.requireNonNull(session, "session");
        this.activeKeys.clear();
        this.draggingCamera = false;
    }

    public void setGameplayActive(boolean gameplayActive) {
        this.gameplayActive = gameplayActive;
        if (!gameplayActive) {
            this.activeKeys.clear();
            this.draggingCamera = false;
        }
    }

    public void updateSnapshot(WorldSnapshot snapshot) {
        this.latestSnapshot = snapshot;
    }

    public void setOnReloadAssets(Runnable onReloadAssetsCallback) {
        this.onReloadAssetsCallback = onReloadAssetsCallback;
    }

    public void setOnPauseMenu(Runnable onPauseMenuCallback) {
        this.onPauseMenuCallback = onPauseMenuCallback;
    }

    /**
     * Emits continuous isometric directional movement commands once per simulation step using
     * the player's configured {@link ControlBindingsProfile} (plus unbound arrow keys as secondary fallback).
     */
    public void pollContinuousMovement() {
        if (!gameplayActive) {
            return;
        }
        boolean up = isActionKeyHeld(ControlAction.MOVE_UP, KeyCode.UP);
        boolean down = isActionKeyHeld(ControlAction.MOVE_DOWN, KeyCode.DOWN);
        boolean left = isActionKeyHeld(ControlAction.MOVE_LEFT, KeyCode.LEFT);
        boolean right = isActionKeyHeld(ControlAction.MOVE_RIGHT, KeyCode.RIGHT);

        translator.translateDirectionalInput(up, down, left, right, latestSnapshot)
                .ifPresent(session::submit);
    }

    private boolean isActionKeyHeld(ControlAction action, KeyCode fallbackArrow) {
        String token = bindingsProfile.get(action).primaryKey();
        for (KeyCode held : activeKeys) {
            if (held.name().equals(token)) {
                return true;
            }
        }
        if (activeKeys.contains(fallbackArrow)) {
            Optional<ControlAction> rebound = bindingsProfile.findActionForKey(fallbackArrow.name());
            return rebound.isEmpty() || rebound.get() == action;
        }
        return false;
    }

    public boolean isPointerInsideCanvas() {
        return pointerInsideCanvas;
    }

    public double getHoverScreenX() {
        return hoverScreenX;
    }

    public double getHoverScreenY() {
        return hoverScreenY;
    }

    private void handleMouseMoved(MouseEvent event) {
        if (!gameplayActive) {
            return;
        }
        pointerInsideCanvas = true;
        hoverScreenX = event.getX();
        hoverScreenY = event.getY();
    }

    private void handleMousePressed(MouseEvent event) {
        if (!gameplayActive) {
            return;
        }
        hoverScreenX = event.getX();
        hoverScreenY = event.getY();

        if (event.getButton() == MouseButton.SECONDARY || event.getButton() == MouseButton.MIDDLE) {
            draggingCamera = true;
            lastDragScreenX = event.getX();
            lastDragScreenY = event.getY();
            camera.setFollowTarget(false);
            event.consume();
            return;
        }

        if (event.getButton() == MouseButton.PRIMARY) {
            translator.translatePrimaryWorldClick(event.getX(), event.getY(), camera, latestSnapshot)
                    .ifPresent(session::submit);
            event.consume();
        }
    }

    private void handleMouseDragged(MouseEvent event) {
        if (!gameplayActive) {
            return;
        }
        hoverScreenX = event.getX();
        hoverScreenY = event.getY();

        if (draggingCamera) {
            double dx = event.getX() - lastDragScreenX;
            double dy = event.getY() - lastDragScreenY;
            lastDragScreenX = event.getX();
            lastDragScreenY = event.getY();
            camera.panByScreenDelta(dx, dy);
            event.consume();
        }
    }

    private void handleMouseReleased(MouseEvent event) {
        if (event.getButton() == MouseButton.SECONDARY || event.getButton() == MouseButton.MIDDLE) {
            draggingCamera = false;
            if (gameplayActive) {
                event.consume();
            }
        }
    }

    private void handleScroll(ScrollEvent event) {
        if (!gameplayActive || event.getDeltaY() == 0.0) {
            return;
        }
        double factor = event.getDeltaY() > 0 ? 1.12 : (1.0 / 1.12);
        camera.zoomAtScreenPoint(factor, event.getX(), event.getY());
        event.consume();
    }

    private void handleKeyPressed(KeyEvent event) {
        if (!gameplayActive) {
            return;
        }
        KeyCode code = event.getCode();
        activeKeys.add(code);

        Optional<ControlAction> boundAction = bindingsProfile.findActionForKey(code.name());
        if (boundAction.isPresent()) {
            switch (boundAction.get()) {
                case RELOAD_ASSETS -> {
                    if (onReloadAssetsCallback != null) {
                        onReloadAssetsCallback.run();
                    }
                    event.consume();
                    return;
                }
                case PAUSE_MENU -> {
                    if (onPauseMenuCallback != null) {
                        onPauseMenuCallback.run();
                    }
                    event.consume();
                    return;
                }
                case CENTER_CAMERA -> {
                    camera.setFollowTarget(true);
                    event.consume();
                    return;
                }
                case USE_CLASS_ABILITY -> {
                    session.submit(new UseClassAbilityCommand());
                    event.consume();
                    return;
                }
                case INTERACT_CONFIRM -> {
                    translator.translateContextInteractOrAttack(latestSnapshot)
                            .ifPresent(session::submit);
                    event.consume();
                    return;
                }
                case QUICK_SLOT_1 -> {
                    translator.translateNumberShortcut(0, latestSnapshot).ifPresent(session::submit);
                    event.consume();
                    return;
                }
                case QUICK_SLOT_2 -> {
                    translator.translateNumberShortcut(1, latestSnapshot).ifPresent(session::submit);
                    event.consume();
                    return;
                }
                case QUICK_SLOT_3 -> {
                    translator.translateNumberShortcut(2, latestSnapshot).ifPresent(session::submit);
                    event.consume();
                    return;
                }
                case QUICK_SLOT_4 -> {
                    translator.translateNumberShortcut(3, latestSnapshot).ifPresent(session::submit);
                    event.consume();
                    return;
                }
                default -> {
                    return;
                }
            }
        }

        int shortcutIndex = toZeroBasedDigitIndex(code);
        if (shortcutIndex >= 0) {
            translator.translateNumberShortcut(shortcutIndex, latestSnapshot)
                    .ifPresent(session::submit);
        }
    }

    private void handleKeyReleased(KeyEvent event) {
        activeKeys.remove(event.getCode());
    }

    private static int toZeroBasedDigitIndex(KeyCode code) {
        return switch (code) {
            case DIGIT1, NUMPAD1 -> 0;
            case DIGIT2, NUMPAD2 -> 1;
            case DIGIT3, NUMPAD3 -> 2;
            case DIGIT4, NUMPAD4 -> 3;
            case DIGIT5, NUMPAD5 -> 4;
            case DIGIT6, NUMPAD6 -> 5;
            case DIGIT7, NUMPAD7 -> 6;
            case DIGIT8, NUMPAD8 -> 7;
            case DIGIT9, NUMPAD9 -> 8;
            default -> -1;
        };
    }
}
