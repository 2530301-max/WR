package com.whatremain.javafx;

import com.whatremain.javafx.asset.VisualAssetCatalog;
import com.whatremain.javafx.input.JavaFxInputController;
import com.whatremain.javafx.iso.Camera2D;
import com.whatremain.javafx.render.IsometricCanvasRenderer;
import com.whatremain.javafx.ui.HudAndDialogueOverlay;
import com.whatremain.runtime.GameSession;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.EntityView;
import com.whatremain.runtime.snapshot.WorldSnapshot;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

/**
 * Primary JavaFX entry point for <b>WhatRemain</b>.
 *
 * <p>Wires a pure-Java {@link GameSession} to the hybrid {@code StackPane(Canvas worldCanvas, HudAndDialogueOverlay)}
 * presentation pipeline via {@link FixedStepGameLoop} and {@link JavaFxInputController}.
 */
public final class WhatRemainFxApplication extends Application {

    private static final double INITIAL_WIDTH = 1280.0;
    private static final double INITIAL_HEIGHT = 760.0;

    private FixedStepGameLoop gameLoop;
    private int renderedFrames;

    @Override
    public void start(Stage primaryStage) {
        boolean smokeTestMode = getParameters().getRaw().contains("--smoke-test")
                || Boolean.getBoolean("whatremain.smokeTest");
        GameSession session = GameSession.createDemoSession();
        WorldSnapshot initialSnapshot = session.snapshot();

        Camera2D camera = new Camera2D(INITIAL_WIDTH, INITIAL_HEIGHT);
        centerCameraInitially(camera, initialSnapshot);

        VisualAssetCatalog assetCatalog = new VisualAssetCatalog();
        IsometricCanvasRenderer worldRenderer = new IsometricCanvasRenderer(assetCatalog);
        HudAndDialogueOverlay hudOverlay = new HudAndDialogueOverlay(session, assetCatalog);
        JavaFxInputController inputController = new JavaFxInputController(session, camera);
        inputController.updateSnapshot(initialSnapshot);

        Canvas worldCanvas = new Canvas(INITIAL_WIDTH, INITIAL_HEIGHT);
        StackPane root = new StackPane(worldCanvas, hudOverlay);
        worldCanvas.widthProperty().bind(root.widthProperty());
        worldCanvas.heightProperty().bind(root.heightProperty());

        Scene scene = new Scene(root, INITIAL_WIDTH, INITIAL_HEIGHT, Color.web("#0d0f13"));
        inputController.attach(scene, worldCanvas);

        gameLoop = new FixedStepGameLoop(
                session,
                inputController::pollContinuousMovement,
                (prevSnap, currSnap, alpha, frameDelta, events) -> {
                    inputController.updateSnapshot(currSnap);
                    worldRenderer.ingestEvents(events, currSnap);
                    worldRenderer.render(worldCanvas, prevSnap, currSnap, alpha, frameDelta, camera, inputController);
                    hudOverlay.updateFromSnapshot(currSnap, events);
                    renderedFrames++;
                    if (smokeTestMode && renderedFrames >= 3) {
                        gameLoop.stop();
                        Platform.exit();
                    }
                });

        primaryStage.setTitle("WhatRemain — Isometric Post-Apocalyptic Dark Fantasy Prototype");
        primaryStage.setMinWidth(960);
        primaryStage.setMinHeight(600);
        primaryStage.setScene(scene);
        primaryStage.show();

        gameLoop.start();
    }

    @Override
    public void stop() {
        if (gameLoop != null) {
            gameLoop.stop();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }

    private static void centerCameraInitially(Camera2D camera, WorldSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        if (snapshot.entities() != null) {
            for (EntityView entity : snapshot.entities()) {
                if (entity.kind() == EntityKind.PLAYER) {
                    camera.centerOnWorld(entity.worldX(), entity.worldY(), entity.worldZ());
                    return;
                }
            }
        }
        camera.centerOnWorld(snapshot.mapWidth() * 0.5, snapshot.mapHeight() * 0.5, 0.0);
    }
}
