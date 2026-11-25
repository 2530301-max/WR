package com.whatremain.javafx.input;

import com.whatremain.javafx.iso.Camera2D;
import com.whatremain.runtime.GameSession;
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
import java.util.Set;

/**
 * Binds JavaFX mouse, scroll, and keyboard events on the {@link Canvas} and {@link Scene},
 * managing purely visual camera controls (pan, zoom, follow lock) locally and delegating
 * gameplay actions to {@link InputTranslator} so only pure {@code GameCommand} records enter {@link GameSession}.
 */
public final class JavaFxInputController {

    private final GameSession session;
    private final Camera2D camera;
    private final InputTranslator translator;

    private final Set<KeyCode> activeKeys = EnumSet.noneOf(KeyCode.class);
    private WorldSnapshot latestSnapshot;

    private double hoverScreenX = -1.0;
    private double hoverScreenY = -1.0;
    private boolean pointerInsideCanvas;

    private boolean draggingCamera;
    private double lastDragScreenX;
    private double lastDragScreenY;

    public JavaFxInputController(GameSession session, Camera2D camera) {
        this(session, camera, new InputTranslator());
    }

    public JavaFxInputController(GameSession session, Camera2D camera, InputTranslator translator) {
        this.session = Objects.requireNonNull(session, "session");
        this.camera = Objects.requireNonNull(camera, "camera");
        this.translator = Objects.requireNonNull(translator, "translator");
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

    public void updateSnapshot(WorldSnapshot snapshot) {
        this.latestSnapshot = snapshot;
    }

    /**
     * Emits continuous isometric directional movement commands once per simulation step if WASD/Arrows are held.
     */
    public void pollContinuousMovement() {
        boolean up = activeKeys.contains(KeyCode.W) || activeKeys.contains(KeyCode.UP);
        boolean down = activeKeys.contains(KeyCode.S) || activeKeys.contains(KeyCode.DOWN);
        boolean left = activeKeys.contains(KeyCode.A) || activeKeys.contains(KeyCode.LEFT);
        boolean right = activeKeys.contains(KeyCode.D) || activeKeys.contains(KeyCode.RIGHT);

        translator.translateDirectionalInput(up, down, left, right, latestSnapshot)
                .ifPresent(session::submit);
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
        pointerInsideCanvas = true;
        hoverScreenX = event.getX();
        hoverScreenY = event.getY();
    }

    private void handleMousePressed(MouseEvent event) {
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
            event.consume();
        }
    }

    private void handleScroll(ScrollEvent event) {
        if (event.getDeltaY() == 0.0) {
            return;
        }
        double factor = event.getDeltaY() > 0 ? 1.12 : (1.0 / 1.12);
        camera.zoomAtScreenPoint(factor, event.getX(), event.getY());
        event.consume();
    }

    private void handleKeyPressed(KeyEvent event) {
        KeyCode code = event.getCode();
        activeKeys.add(code);

        if (code == KeyCode.SPACE || code == KeyCode.C) {
            camera.setFollowTarget(true);
            return;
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
