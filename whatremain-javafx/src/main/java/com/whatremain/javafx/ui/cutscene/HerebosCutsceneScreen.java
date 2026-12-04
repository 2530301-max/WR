package com.whatremain.javafx.ui.cutscene;

import com.whatremain.javafx.asset.SpriteFrame;
import com.whatremain.javafx.asset.VisualAssetManager;
import com.whatremain.javafx.input.binding.GamepadButton;
import com.whatremain.javafx.iso.Camera2D;
import com.whatremain.javafx.iso.IsometricProjection;
import com.whatremain.javafx.iso.RenderQueueSorter;
import com.whatremain.javafx.iso.RenderSubLayer;
import com.whatremain.javafx.iso.RenderableItem;
import com.whatremain.javafx.iso.ScreenPoint;
import com.whatremain.javafx.ui.screens.ArpgUiTheme;
import com.whatremain.javafx.ui.screens.NavigableArpgScreen;
import com.whatremain.javafx.ui.screens.UiNavInput;
import com.whatremain.runtime.CharacterClassId;
import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.FacingDirection;
import javafx.animation.AnimationTimer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Dramatic Level 5 finale cutscene inside the opulent Golden Treasure Hall:
 * Herebos Fiel tries to justify Lyra's sacrifice, is cut off mid-sentence by the hero's
 * sudden lunge, and transitions directly into live gameplay combat.
 */
public final class HerebosCutsceneScreen implements NavigableArpgScreen {

    private static final int STAGE_SIZE = 9;
    private static final LinearGradient GOLDEN_HALL_VOID = new LinearGradient(
            0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0.0, Color.web("#1c1306")),
            new Stop(1.0, Color.web("#0c090e")));

    private final VisualAssetManager assets;
    private final CutsceneAudioHook audioHook;
    private final Consumer<CharacterClassId> onTransitionToCombat;

    private final StackPane root = new StackPane();
    private final Canvas stageCanvas = new Canvas(1280, 760);
    private final BorderPane overlayPane = new BorderPane();

    private final Label chapterBadge = new Label("EPÍLOGO DE CONFRONTACIÓN  •  SALA DE LAS RIQUEZAS");
    private final Label speakerLabel = new Label();
    private final Label subtitleLabel = new Label();
    private final Label combatAlertLabel = new Label();
    private final ProgressBar timelineBar = new ProgressBar(0.0);
    private final Button attackNowButton = new Button("Atacar ahora [Espacio / Enter / Botón A]");

    private final AnimationTimer timer;
    private HerebosCutsceneModel model;
    private CharacterClassId activeClassId = CharacterClassId.PALADIN;
    private boolean transitionDispatched;
    private long lastFrameNanos = -1L;

    public HerebosCutsceneScreen(
            VisualAssetManager assets,
            Consumer<CharacterClassId> onTransitionToCombat) {
        this(assets, CutsceneAudioHook.NO_OP, onTransitionToCombat);
    }

    public HerebosCutsceneScreen(
            VisualAssetManager assets,
            CutsceneAudioHook audioHook,
            Consumer<CharacterClassId> onTransitionToCombat) {
        this.assets = Objects.requireNonNull(assets, "assets");
        this.audioHook = Objects.requireNonNull(audioHook, "audioHook");
        this.onTransitionToCombat = Objects.requireNonNull(onTransitionToCombat, "onTransitionToCombat");
        this.model = new HerebosCutsceneModel(activeClassId);

        buildLayout();
        this.timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (lastFrameNanos < 0L) {
                    lastFrameNanos = now;
                }
                double dt = Math.min(0.05, Math.max(0.0, (now - lastFrameNanos) / 1_000_000_000.0));
                lastFrameNanos = now;

                model.update(dt);
                dispatchPendingAudioCues();
                renderFrame();
                refreshOverlayText();

                if (model.isFinished()) {
                    transitionIntoCombatOnce();
                }
            }
        };
    }

    public void playForClass(CharacterClassId classId) {
        this.activeClassId = Objects.requireNonNull(classId, "classId");
        this.model = new HerebosCutsceneModel(classId);
        this.transitionDispatched = false;
        this.lastFrameNanos = -1L;
        refreshOverlayText();
    }

    @Override
    public Region getRoot() {
        return root;
    }

    @Override
    public void onShow() {
        if (model == null) {
            model = new HerebosCutsceneModel(activeClassId);
        }
        model.reset();
        transitionDispatched = false;
        lastFrameNanos = -1L;
        dispatchPendingAudioCues();
        refreshOverlayText();
        renderFrame();
        timer.start();
    }

    @Override
    public void onHide() {
        timer.stop();
    }

    @Override
    public boolean handleKeyPressed(KeyEvent event) {
        KeyCode code = event.getCode();
        if (code == KeyCode.SPACE || code == KeyCode.ENTER || code == KeyCode.ESCAPE) {
            interruptAndAttack();
            return true;
        }
        return true;
    }

    @Override
    public boolean handleGamepadButton(GamepadButton button) {
        return UiNavInput.fromGamepad(button).map(nav -> {
            if (nav == UiNavInput.CONFIRM || nav == UiNavInput.CANCEL) {
                interruptAndAttack();
                return true;
            }
            return false;
        }).orElse(false);
    }

    private void interruptAndAttack() {
        if (model != null && model.requestSkip()) {
            dispatchPendingAudioCues();
        }
        transitionIntoCombatOnce();
    }

    private void transitionIntoCombatOnce() {
        if (transitionDispatched) {
            return;
        }
        transitionDispatched = true;
        timer.stop();
        onTransitionToCombat.accept(activeClassId);
    }

    private void dispatchPendingAudioCues() {
        if (model == null) {
            return;
        }
        for (String cue : model.drainAudioCues()) {
            audioHook.playCue(cue);
        }
    }

    private void buildLayout() {
        root.setStyle("-fx-background-color: #0c090e;");

        stageCanvas.widthProperty().bind(root.widthProperty());
        stageCanvas.heightProperty().bind(root.heightProperty());

        chapterBadge.setStyle(
                "-fx-text-fill: #fde68a; -fx-font-family: 'Consolas'; -fx-font-size: 12px; -fx-font-weight: bold;");

        attackNowButton.setFocusTraversable(false);
        attackNowButton.setStyle(ArpgUiTheme.arpgButtonStyle(true, true, true));
        attackNowButton.setOnAction(e -> interruptAndAttack());

        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        HBox topLetterbox = new HBox(12, chapterBadge, topSpacer, attackNowButton);
        topLetterbox.setAlignment(Pos.CENTER_LEFT);
        topLetterbox.setPadding(new Insets(16, 26, 16, 26));
        topLetterbox.setStyle("-fx-background-color: rgba(16, 12, 6, 0.92);"
                + "-fx-border-color: #9a7b4f; -fx-border-width: 0 0 1 0;");
        overlayPane.setTop(topLetterbox);

        speakerLabel.setStyle(
                "-fx-text-fill: #fbbf24; -fx-font-family: 'Georgia'; -fx-font-size: 17px; -fx-font-weight: bold;");
        subtitleLabel.setWrapText(true);
        subtitleLabel.setStyle(
                "-fx-text-fill: #fef3c7; -fx-font-family: 'Georgia'; -fx-font-size: 15.5px;");
        combatAlertLabel.setWrapText(true);
        combatAlertLabel.setStyle(
                "-fx-text-fill: #fca5a5; -fx-font-family: 'Consolas'; -fx-font-size: 13px; -fx-font-weight: bold;");

        timelineBar.setMaxWidth(Double.MAX_VALUE);
        timelineBar.setPrefHeight(5);
        timelineBar.setStyle("-fx-accent: #fbbf24; -fx-control-inner-background: #241b0e;");

        VBox bottomLetterbox = new VBox(7, speakerLabel, subtitleLabel, combatAlertLabel, timelineBar);
        bottomLetterbox.setAlignment(Pos.CENTER_LEFT);
        bottomLetterbox.setPadding(new Insets(16, 36, 18, 36));
        bottomLetterbox.setStyle("-fx-background-color: rgba(16, 12, 6, 0.92);"
                + "-fx-border-color: #9a7b4f; -fx-border-width: 1 0 0 0;");
        overlayPane.setBottom(bottomLetterbox);

        overlayPane.setPickOnBounds(false);
        root.getChildren().addAll(stageCanvas, overlayPane);
    }

    private void refreshOverlayText() {
        if (model == null) {
            return;
        }
        speakerLabel.setText("❖ " + model.currentSpeakerLabel());
        subtitleLabel.setText(model.currentSubtitleText());
        boolean alert = model.isCombatAlertVisible();
        combatAlertLabel.setManaged(alert);
        combatAlertLabel.setVisible(alert);
        if (alert) {
            combatAlertLabel.setText("⚔ ¡COMBATE INMINENTE CONTRA HEREBOS FIEL!");
        }
        timelineBar.setProgress(model.getProgressRatio());
    }

    private void renderFrame() {
        double vw = stageCanvas.getWidth();
        double vh = stageCanvas.getHeight();
        if (vw <= 1.0 || vh <= 1.0 || model == null) {
            return;
        }

        GraphicsContext gc = stageCanvas.getGraphicsContext2D();
        gc.setImageSmoothing(false);

        gc.setFill(GOLDEN_HALL_VOID);
        gc.fillRect(0, 0, vw, vh);

        Camera2D cam = new Camera2D(vw, vh);
        cam.setZoom(model.getCameraZoom());
        double shake = model.getCameraShake();
        double t = model.getElapsedSeconds();
        double shakeX = shake > 0.01 ? Math.sin(t * 50.0) * shake * 0.03 : 0.0;
        double shakeY = shake > 0.01 ? Math.cos(t * 57.0) * shake * 0.025 : 0.0;
        cam.centerOnWorld(model.getCameraFocusX() + shakeX, model.getCameraFocusY() + shakeY, 0.45);

        double zoom = cam.getZoom();

        // 1. Opulent Golden Marble Hall (9x9) with raised central dais
        for (int sum = 0; sum <= (STAGE_SIZE - 1) * 2; sum++) {
            for (int row = 0; row < STAGE_SIZE; row++) {
                int col = sum - row;
                if (col < 0 || col >= STAGE_SIZE) {
                    continue;
                }
                boolean isCenterDais = col >= 3 && col <= 6 && row >= 3 && row <= 6;
                int elev = isCenterDais ? 1 : 0;
                SpriteFrame tileFrame = assets.resolveTerrainTile("gilded_marble", elev, false);
                ScreenPoint center = IsometricProjection.tileCenterToScreen(col, row, elev, cam);
                gc.drawImage(
                        tileFrame.atlasImage(),
                        tileFrame.srcX(), tileFrame.srcY(), tileFrame.srcW(), tileFrame.srcH(),
                        center.x() - tileFrame.pivotX() * zoom,
                        center.y() - tileFrame.pivotY() * zoom,
                        tileFrame.srcW() * zoom,
                        tileFrame.srcH() * zoom);
            }
        }

        // 2. Depth-sorted Gilded Pillars, Treasure Piles, Treasury Chests, Hero & Herebos Fiel
        List<RenderableItem> queue = new ArrayList<>();
        int[][] pillarCoords = {{1, 1}, {1, 7}, {7, 1}, {7, 7}};
        for (int i = 0; i < pillarCoords.length; i++) {
            int pc = pillarCoords[i][0];
            int pr = pillarCoords[i][1];
            queue.add(RenderableItem.ofFootprint(
                    10L + i, RenderSubLayer.WALL_OCCLUDER, pc, pr, pc + 1.0, pr + 1.0, 2.0, true,
                    new PillarMarker(pc, pr)));
        }

        double[][] treasures = {{2.5, 2.5}, {6.5, 2.5}, {2.5, 6.5}, {6.5, 6.5}, {5.0, 2.3}, {5.0, 6.7}};
        for (int i = 0; i < treasures.length; i++) {
            queue.add(RenderableItem.ofPoint(
                    30L + i, RenderSubLayer.LOOT_OR_PROP, treasures[i][0], treasures[i][1], 0.0, false,
                    new SceneActor("prop_treasure_pile", EntityKind.PROP, FacingDirection.S, ActionState.IDLE, 1.25)));
        }
        queue.add(RenderableItem.ofPoint(50L, RenderSubLayer.LOOT_OR_PROP, 3.3, 3.3, 1.0, false,
                new SceneActor("loot_royal_treasury", EntityKind.LOOT, FacingDirection.S, ActionState.IDLE, 1.2)));
        queue.add(RenderableItem.ofPoint(51L, RenderSubLayer.LOOT_OR_PROP, 6.2, 5.8, 1.0, false,
                new SceneActor("prop_brazier", EntityKind.PROP, FacingDirection.S, ActionState.IDLE, 1.15)));

        queue.add(RenderableItem.ofPoint(
                100L, RenderSubLayer.ACTOR, model.getHeroX(), model.getHeroY(), 1.0, false,
                new SceneActor(model.getNarrative().heroArchetypeId(), EntityKind.PLAYER,
                        model.getHeroFacing(), model.getHeroState(), 1.4)));
        queue.add(RenderableItem.ofPoint(
                200L, RenderSubLayer.ACTOR, model.getHerebosX(), model.getHerebosY(), 1.0, false,
                new SceneActor("herebos_fiel", EntityKind.ENEMY,
                        model.getHerebosFacing(), model.getHerebosState(), 1.55)));

        for (RenderableItem item : RenderQueueSorter.sort(queue)) {
            if (item.payload() instanceof PillarMarker pm) {
                SpriteFrame wallFrame = assets.resolveWallBlock("obsidian_gold_wall", 2);
                ScreenPoint anchor = IsometricProjection.tileCenterToScreen(pm.col(), pm.row(), 2, cam);
                gc.drawImage(
                        wallFrame.atlasImage(),
                        wallFrame.srcX(), wallFrame.srcY(), wallFrame.srcW(), wallFrame.srcH(),
                        anchor.x() - wallFrame.pivotX() * zoom,
                        anchor.y() - wallFrame.pivotY() * zoom,
                        wallFrame.srcW() * zoom,
                        wallFrame.srcH() * zoom);
            } else if (item.payload() instanceof SceneActor actor) {
                ScreenPoint foot = IsometricProjection.worldToScreen(
                        item.centerWorldX(), item.centerWorldY(), item.worldZ(), cam);

                double shadowR = 13.0 * actor.scaleMultiplier() * zoom;
                gc.setFill(Color.rgb(0, 0, 0, 0.42));
                gc.fillOval(foot.x() - shadowR, foot.y() - shadowR * 0.48, shadowR * 2.0, shadowR * 0.96);

                if ("herebos_fiel".equals(actor.archetypeId())) {
                    gc.setStroke(Color.web("#fbbf24", 0.78));
                    gc.setLineWidth(2.2);
                    gc.strokeOval(foot.x() - shadowR * 1.15, foot.y() - shadowR * 0.56,
                            shadowR * 2.3, shadowR * 1.12);
                }

                SpriteFrame frame = assets.resolveEntitySprite(
                        actor.archetypeId(), actor.kind(), actor.facing(), actor.actionState(), model.getAnimationTick());
                double scale = zoom * actor.scaleMultiplier();
                gc.drawImage(
                        frame.atlasImage(),
                        frame.srcX(), frame.srcY(), frame.srcW(), frame.srcH(),
                        foot.x() - frame.pivotX() * scale,
                        foot.y() - frame.pivotY() * scale,
                        frame.srcW() * scale,
                        frame.srcH() * scale);
            }
        }

        // 3. Shimmering Golden Treasure Dust Particles
        gc.setFill(Color.web("#fde047", 0.55));
        for (int i = 0; i < 24; i++) {
            double px = ((i * 157.0 + t * 28.0) % vw);
            double py = vh - ((i * 89.0 + t * 38.0) % vh);
            gc.fillOval(px, py, 2.8, 2.8);
        }

        // 4. Lunge / Entry Flash
        double flash = model.getAttackFlashAlpha();
        if (flash > 0.005) {
            gc.setFill(Color.rgb(255, 224, 130, Math.max(0.0, Math.min(1.0, flash))));
            gc.fillRect(0, 0, vw, vh);
        }
    }

    private record PillarMarker(int col, int row) {
    }

    private record SceneActor(
            String archetypeId,
            EntityKind kind,
            FacingDirection facing,
            ActionState actionState,
            double scaleMultiplier
    ) {
    }
}
