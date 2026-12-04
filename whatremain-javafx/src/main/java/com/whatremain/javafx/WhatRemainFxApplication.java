package com.whatremain.javafx;

import com.whatremain.javafx.asset.VisualAssetCatalog;
import com.whatremain.javafx.input.JavaFxInputController;
import com.whatremain.javafx.input.binding.ControlBindingsProfile;
import com.whatremain.javafx.input.binding.ControlBindingsStore;
import com.whatremain.javafx.iso.Camera2D;
import com.whatremain.javafx.render.IsometricCanvasRenderer;
import com.whatremain.javafx.ui.HudAndDialogueOverlay;
import com.whatremain.javafx.ui.cutscene.HerebosCutsceneScreen;
import com.whatremain.javafx.ui.cutscene.IntroCutsceneScreen;
import com.whatremain.javafx.ui.screens.CharacterSelectionScreen;
import com.whatremain.javafx.ui.screens.ControlsConfigScreen;
import com.whatremain.javafx.ui.screens.MainMenuScreen;
import com.whatremain.javafx.ui.screens.ScreenRouter;
import com.whatremain.kernel.event.GameEvent;
import com.whatremain.runtime.CharacterClassId;
import com.whatremain.runtime.GameSession;
import com.whatremain.runtime.HerebosEncounterTriggeredEvent;
import com.whatremain.runtime.LevelTransitionedEvent;
import com.whatremain.runtime.command.AttackTargetCommand;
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

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Primary JavaFX entry point for <b>WhatRemain</b>.
 *
 * <p>Coordinates {@link ScreenRouter} across the Start Menu ({@link MainMenuScreen}),
 * Controls Configuration ({@link ControlsConfigScreen}), Character Selection ({@link CharacterSelectionScreen}),
 * and the live isometric gameplay viewport {@code StackPane(Canvas worldCanvas, HudAndDialogueOverlay)}.
 */
public final class WhatRemainFxApplication extends Application {

    private static final double INITIAL_WIDTH = 1280.0;
    private static final double INITIAL_HEIGHT = 760.0;
    private static final String SAVE_FILE_PROPERTY = "whatremain.save.file";

    private FixedStepGameLoop gameLoop;
    private int renderedFrames;
    private GameSession activeSession;

    @Override
    public void start(Stage primaryStage) {
        boolean smokeTestMode = getParameters().getRaw().contains("--smoke-test")
                || Boolean.getBoolean("whatremain.smokeTest");

        Path saveFile = resolveSaveFilePath();
        ControlBindingsStore bindingsStore = new ControlBindingsStore();
        ControlBindingsProfile bindingsProfile = bindingsStore.loadOrDefault();

        VisualAssetCatalog assetCatalog = new VisualAssetCatalog();
        IsometricCanvasRenderer worldRenderer = new IsometricCanvasRenderer(assetCatalog);
        Camera2D camera = new Camera2D(INITIAL_WIDTH, INITIAL_HEIGHT);

        // Bootstrap initial placeholder session for HUD & InputController wiring; replaced on New/Continue Game.
        GameSession bootstrapSession = GameSession.createNewSession(CharacterClassId.PALADIN);
        this.activeSession = bootstrapSession;

        HudAndDialogueOverlay hudOverlay = new HudAndDialogueOverlay(bootstrapSession, assetCatalog, bindingsProfile);
        JavaFxInputController inputController = new JavaFxInputController(bootstrapSession, camera, bindingsProfile);
        inputController.setGameplayActive(false);

        Canvas worldCanvas = new Canvas(INITIAL_WIDTH, INITIAL_HEIGHT);
        StackPane gameplayPane = new StackPane(worldCanvas, hudOverlay);
        worldCanvas.widthProperty().bind(gameplayPane.widthProperty());
        worldCanvas.heightProperty().bind(gameplayPane.heightProperty());

        StackPane root = new StackPane();
        Scene scene = new Scene(root, INITIAL_WIDTH, INITIAL_HEIGHT, Color.web("#0d0f13"));
        ScreenRouter router = new ScreenRouter(root, scene);
        inputController.attach(scene, worldCanvas);

        AtomicReference<MainMenuScreen> mainMenuRef = new AtomicReference<>();
        AtomicReference<ControlsConfigScreen> controlsScreenRef = new AtomicReference<>();
        AtomicReference<CharacterSelectionScreen> charSelectRef = new AtomicReference<>();
        AtomicReference<HerebosCutsceneScreen> herebosCutsceneRef = new AtomicReference<>();

        Runnable returnToMainMenuSaving = () -> {
            stopGameLoop();
            inputController.setGameplayActive(false);
            if (activeSession != null) {
                boolean bossAlreadySlain = activeSession.isHerebosHallActive()
                        && activeSession.snapshot().playerHud().livingEnemies() == 0;
                if (activeSession.isCampaignCompleted() || bossAlreadySlain) {
                    GameSession.clearSavedSession(saveFile);
                    mainMenuRef.get().markRunFinished();
                    this.activeSession = null;
                } else {
                    try {
                        activeSession.saveToFile(saveFile);
                    } catch (RuntimeException ignored) {
                        // Preserve menu navigation even if filesystem save fails
                    }
                }
            }
            router.showScreen(mainMenuRef.get());
        };

        inputController.setOnReloadAssets(() -> {
            if (activeSession != null) {
                worldRenderer.reloadVisualAssets(activeSession.snapshot());
                hudOverlay.onAssetsReloaded();
            }
        });
        inputController.setOnPauseMenu(returnToMainMenuSaving);

        java.util.function.BiConsumer<GameSession, Boolean> activateGameplaySession = (session, resetHud) -> {
            stopGameLoop();
            this.activeSession = session;
            this.renderedFrames = 0;

            WorldSnapshot initialSnapshot = session.snapshot();
            centerCameraInitially(camera, initialSnapshot);
            camera.setFollowTarget(true);

            if (resetHud) {
                hudOverlay.setSession(session);
            }
            hudOverlay.updateFromSnapshot(initialSnapshot, java.util.List.of());
            inputController.setSession(session);
            inputController.updateSnapshot(initialSnapshot);
            inputController.setGameplayActive(true);

            router.showGameplay(gameplayPane);

            gameLoop = new FixedStepGameLoop(
                    session,
                    inputController::pollContinuousMovement,
                    (prevSnap, currSnap, alpha, frameDelta, events) -> {
                        inputController.updateSnapshot(currSnap);
                        worldRenderer.ingestEvents(events, currSnap);
                        worldRenderer.render(worldCanvas, prevSnap, currSnap, alpha, frameDelta, camera, inputController);
                        hudOverlay.updateFromSnapshot(currSnap, events);
                        renderedFrames++;

                        boolean triggeredHerebos = false;
                        boolean demoVictoryAchieved = false;
                        for (GameEvent ev : events) {
                            if (ev instanceof HerebosEncounterTriggeredEvent) {
                                triggeredHerebos = true;
                                break;
                            }
                            if (ev instanceof LevelTransitionedEvent lt && lt.campaignCompleted()) {
                                demoVictoryAchieved = true;
                            }
                        }
                        if (triggeredHerebos) {
                            stopGameLoop();
                            inputController.setGameplayActive(false);
                            herebosCutsceneRef.get().playForClass(session.playerClassId());
                            router.showScreen(herebosCutsceneRef.get());
                            return;
                        }
                        if (demoVictoryAchieved) {
                            stopGameLoop();
                            inputController.setGameplayActive(false);
                            this.activeSession = null;
                            GameSession.clearSavedSession(saveFile);
                            mainMenuRef.get().markRunFinished();
                            router.showScreen(mainMenuRef.get());
                            return;
                        }

                        if (smokeTestMode && renderedFrames >= 3) {
                            stopGameLoop();
                            Platform.exit();
                        }
                    });
            gameLoop.start();
        };
        java.util.function.Consumer<GameSession> startGameplay = session -> activateGameplaySession.accept(session, true);

        MainMenuScreen mainMenu = new MainMenuScreen(
                () -> GameSession.hasSavedSession(saveFile),
                () -> router.showScreen(charSelectRef.get()),
                () -> {
                    Optional<GameSession> loaded = GameSession.loadFromFile(saveFile);
                    if (loaded.isPresent()) {
                        startGameplay.accept(loaded.get());
                    } else {
                        mainMenuRef.get().onShow();
                    }
                },
                () -> router.showScreen(controlsScreenRef.get()),
                () -> {
                    stopGameLoop();
                    Platform.exit();
                });

        ControlsConfigScreen controlsScreen = new ControlsConfigScreen(
                bindingsProfile,
                bindingsStore,
                applied -> hudOverlay.refreshControlsLegend(),
                () -> router.showScreen(mainMenuRef.get()));

        HerebosCutsceneScreen herebosCutscene = new HerebosCutsceneScreen(
                assetCatalog,
                classId -> {
                    if (activeSession != null) {
                        activeSession.snapshot().entities().stream()
                                .filter(e -> e.kind() == EntityKind.ENEMY && e.alive())
                                .findFirst()
                                .ifPresent(herebos -> activeSession.submit(new AttackTargetCommand(herebos.id())));
                        activateGameplaySession.accept(activeSession, false);
                    }
                });

        IntroCutsceneScreen introCutscene = new IntroCutsceneScreen(
                assetCatalog,
                classId -> startGameplay.accept(GameSession.createNewSession(classId)));

        CharacterSelectionScreen characterSelection = new CharacterSelectionScreen(
                GameSession.availableClasses(),
                assetCatalog,
                bindingsProfile,
                classId -> {
                    introCutscene.playForClass(classId);
                    router.showScreen(introCutscene);
                },
                () -> router.showScreen(mainMenuRef.get()));

        mainMenuRef.set(mainMenu);
        controlsScreenRef.set(controlsScreen);
        charSelectRef.set(characterSelection);
        herebosCutsceneRef.set(herebosCutscene);

        primaryStage.setTitle("WhatRemain — RPG de Acción Isométrico");
        primaryStage.setMinWidth(960);
        primaryStage.setMinHeight(600);
        primaryStage.setScene(scene);

        router.showScreen(mainMenu);
        primaryStage.show();

        if (smokeTestMode) {
            router.showScreen(controlsScreen);
            router.showScreen(characterSelection);
            introCutscene.playForClass(CharacterClassId.PALADIN);
            router.showScreen(introCutscene);
            herebosCutscene.playForClass(CharacterClassId.PALADIN);
            router.showScreen(herebosCutscene);
            startGameplay.accept(GameSession.createNewSession(CharacterClassId.PALADIN));
        }
    }

    @Override
    public void stop() {
        stopGameLoop();
    }

    private void stopGameLoop() {
        if (gameLoop != null) {
            gameLoop.stop();
            gameLoop = null;
        }
    }

    private static Path resolveSaveFilePath() {
        String configured = System.getProperty(SAVE_FILE_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured.trim());
        }
        return Path.of("saves", "continue.properties");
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
