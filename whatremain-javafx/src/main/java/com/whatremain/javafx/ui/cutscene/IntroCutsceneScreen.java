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
 * Skippable isometric intro cutscene played once after character selection on New Game:
 * a giant abyssal Archon emerges from a rift and abducts the protagonist's sister toward the dungeon depths.
 */
public final class IntroCutsceneScreen implements NavigableArpgScreen {

    private static final int STAGE_SIZE = 9;
    private static final LinearGradient SKY_VOID_GRADIENT = new LinearGradient(
            0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0.0, Color.web("#07060b")),
            new Stop(1.0, Color.web("#160e19")));

    private final VisualAssetManager assets;
    private final CutsceneAudioHook audioHook;
    private final Consumer<CharacterClassId> onCutsceneFinished;

    private final StackPane root = new StackPane();
    private final Canvas stageCanvas = new Canvas(1280, 760);
    private final BorderPane overlayPane = new BorderPane();

    private final Label chapterBadge = new Label("PRÓLOGO  •  EL RAPTO EN EL UMBRAL");
    private final Label speakerLabel = new Label();
    private final Label subtitleLabel = new Label();
    private final Label objectiveLabel = new Label();
    private final ProgressBar timelineBar = new ProgressBar(0.0);
    private final Button skipButton = new Button("Saltar cinemática [Espacio / Esc / Botón A]");

    private final AnimationTimer timer;
    private IntroCutsceneModel model;
    private CharacterClassId activeClassId = CharacterClassId.PALADIN;
    private boolean completionDispatched;
    private long lastFrameNanos = -1L;

    public IntroCutsceneScreen(
            VisualAssetManager assets,
            Consumer<CharacterClassId> onCutsceneFinished) {
        this(assets, CutsceneAudioHook.NO_OP, onCutsceneFinished);
    }

    public IntroCutsceneScreen(
            VisualAssetManager assets,
            CutsceneAudioHook audioHook,
            Consumer<CharacterClassId> onCutsceneFinished) {
        this.assets = Objects.requireNonNull(assets, "assets");
        this.audioHook = Objects.requireNonNull(audioHook, "audioHook");
        this.onCutsceneFinished = Objects.requireNonNull(onCutsceneFinished, "onCutsceneFinished");
        this.model = new IntroCutsceneModel(activeClassId);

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
                    completeCutsceneOnce();
                }
            }
        };
    }

    public void playForClass(CharacterClassId classId) {
        this.activeClassId = Objects.requireNonNull(classId, "classId");
        this.model = new IntroCutsceneModel(classId);
        this.completionDispatched = false;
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
            model = new IntroCutsceneModel(activeClassId);
        }
        model.reset();
        completionDispatched = false;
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
            skipAndProceed();
            return true;
        }
        return true;
    }

    @Override
    public boolean handleGamepadButton(GamepadButton button) {
        return UiNavInput.fromGamepad(button).map(nav -> {
            if (nav == UiNavInput.CONFIRM || nav == UiNavInput.CANCEL) {
                skipAndProceed();
                return true;
            }
            return false;
        }).orElse(false);
    }

    private void skipAndProceed() {
        if (model != null && model.requestSkip()) {
            dispatchPendingAudioCues();
        }
        completeCutsceneOnce();
    }

    private void completeCutsceneOnce() {
        if (completionDispatched) {
            return;
        }
        completionDispatched = true;
        timer.stop();
        onCutsceneFinished.accept(activeClassId);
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
        root.setStyle("-fx-background-color: #050608;");

        stageCanvas.widthProperty().bind(root.widthProperty());
        stageCanvas.heightProperty().bind(root.heightProperty());

        // Top cinematic letterbox bar + skip control
        chapterBadge.setStyle(
                "-fx-text-fill: #d6b887; -fx-font-family: 'Consolas'; -fx-font-size: 12px; -fx-font-weight: bold;");

        skipButton.setFocusTraversable(false);
        skipButton.setStyle(ArpgUiTheme.arpgButtonStyle(true, true, false));
        skipButton.setOnAction(e -> skipAndProceed());

        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        HBox topLetterbox = new HBox(12, chapterBadge, topSpacer, skipButton);
        topLetterbox.setAlignment(Pos.CENTER_LEFT);
        topLetterbox.setPadding(new Insets(16, 26, 16, 26));
        topLetterbox.setStyle("-fx-background-color: rgba(5, 6, 8, 0.94);"
                + "-fx-border-color: #4b3f30; -fx-border-width: 0 0 1 0;");
        overlayPane.setTop(topLetterbox);

        // Bottom cinematic letterbox bar + dramatic subtitle & objective
        speakerLabel.setStyle(
                "-fx-text-fill: #f5c976; -fx-font-family: 'Georgia'; -fx-font-size: 17px; -fx-font-weight: bold;");
        subtitleLabel.setWrapText(true);
        subtitleLabel.setStyle(
                "-fx-text-fill: #f3ead8; -fx-font-family: 'Georgia'; -fx-font-size: 15.5px;");
        objectiveLabel.setWrapText(true);
        objectiveLabel.setStyle(
                "-fx-text-fill: #fda4af; -fx-font-family: 'Consolas'; -fx-font-size: 13px; -fx-font-weight: bold;");

        timelineBar.setMaxWidth(Double.MAX_VALUE);
        timelineBar.setPrefHeight(5);
        timelineBar.setStyle("-fx-accent: #f5b942; -fx-control-inner-background: #1b1820;");

        VBox bottomLetterbox = new VBox(7, speakerLabel, subtitleLabel, objectiveLabel, timelineBar);
        bottomLetterbox.setAlignment(Pos.CENTER_LEFT);
        bottomLetterbox.setPadding(new Insets(16, 36, 18, 36));
        bottomLetterbox.setStyle("-fx-background-color: rgba(5, 6, 8, 0.94);"
                + "-fx-border-color: #4b3f30; -fx-border-width: 1 0 0 0;");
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
        boolean showObj = model.isObjectiveBannerVisible();
        objectiveLabel.setManaged(showObj);
        objectiveLabel.setVisible(showObj);
        if (showObj) {
            objectiveLabel.setText("⚔ " + model.getNarrative().objectiveBannerEs());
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

        gc.setFill(SKY_VOID_GRADIENT);
        gc.fillRect(0, 0, vw, vh);

        Camera2D cam = new Camera2D(vw, vh);
        cam.setZoom(model.getCameraZoom());
        double shake = model.getCameraShake();
        double t = model.getElapsedSeconds();
        double shakeX = shake > 0.01 ? Math.sin(t * 47.0) * shake * 0.03 : 0.0;
        double shakeY = shake > 0.01 ? Math.cos(t * 53.0) * shake * 0.025 : 0.0;
        cam.centerOnWorld(model.getCameraFocusX() + shakeX, model.getCameraFocusY() + shakeY, 0.35);

        double zoom = cam.getZoom();

        // 1. Isometric Sanctuary Stage Tiles (9x9)
        for (int sum = 0; sum <= (STAGE_SIZE - 1) * 2; sum++) {
            for (int row = 0; row < STAGE_SIZE; row++) {
                int col = sum - row;
                if (col < 0 || col >= STAGE_SIZE) {
                    continue;
                }
                boolean isPortalDais = col >= 6 && row <= 2;
                boolean isSanctuaryPath = (col >= 2 && col <= 6 && row >= 2 && row <= 6);
                int elev = isPortalDais ? 1 : 0;
                String terrainId = isPortalDais || isSanctuaryPath ? "ancient_flagstone" : "scorched_earth";
                SpriteFrame tileFrame = assets.resolveTerrainTile(terrainId, elev, false);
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

        // 2. Abyssal Rift Vortex at (7.0, 2.0)
        if (model.getRiftIntensity() > 0.01) {
            ScreenPoint riftPt = IsometricProjection.worldToScreen(7.0, 2.0, 1.0, cam);
            double rInt = model.getRiftIntensity();
            double rx = (28.0 + Math.sin(t * 6.0) * 5.0) * rInt * zoom;
            double ry = rx * 0.52;
            gc.setFill(Color.web("#3b0764", 0.65 * rInt));
            gc.fillOval(riftPt.x() - rx, riftPt.y() - ry, rx * 2, ry * 2);
            gc.setStroke(Color.web("#f43f5e", 0.90 * rInt));
            gc.setLineWidth(2.6);
            gc.strokeOval(riftPt.x() - rx * 0.72, riftPt.y() - ry * 0.72, rx * 1.44, ry * 1.44);
        }

        // 3. Depth-sorted Props, Hero, Sister Lyra, and Giant Archon
        List<RenderableItem> queue = new ArrayList<>();
        queue.add(RenderableItem.ofPoint(10L, RenderSubLayer.LOOT_OR_PROP, 2.4, 3.2, 0.0, false,
                new SceneActor("prop_brazier", EntityKind.PROP, FacingDirection.S, ActionState.IDLE, 1.1, 1.0)));
        queue.add(RenderableItem.ofPoint(11L, RenderSubLayer.LOOT_OR_PROP, 5.4, 6.2, 0.0, false,
                new SceneActor("prop_obelisk", EntityKind.PROP, FacingDirection.S, ActionState.IDLE, 1.1, 1.0)));

        IntroCutsceneNarrative nar = model.getNarrative();
        queue.add(RenderableItem.ofPoint(
                100L, RenderSubLayer.ACTOR, model.getHeroX(), model.getHeroY(), 0.0, false,
                new SceneActor(nar.heroArchetypeId(), EntityKind.PLAYER,
                        model.getHeroFacing(), model.getHeroState(), 1.35, 1.0)));

        if (model.isSisterVisible()) {
            queue.add(RenderableItem.ofPoint(
                    200L, RenderSubLayer.ACTOR, model.getSisterX(), model.getSisterY(), model.getSisterZ(), false,
                    new SceneActor(nar.sisterArchetypeId(), EntityKind.NPC,
                            model.getSisterFacing(), model.getSisterState(), 1.25, 1.0)));
        }

        if (model.isBossVisible()) {
            // Giant boss rendered at 2.85x scale so he looms dramatically over both siblings
            queue.add(RenderableItem.ofPoint(
                    300L, RenderSubLayer.ACTOR, model.getBossX(), model.getBossY(), model.getBossZ(), false,
                    new SceneActor("archon_malakor", EntityKind.ENEMY,
                            model.getBossFacing(), model.getBossState(), 2.85, model.getBossOpacity())));
        }

        for (RenderableItem item : RenderQueueSorter.sort(queue)) {
            SceneActor actor = (SceneActor) item.payload();
            ScreenPoint foot = IsometricProjection.worldToScreen(
                    item.centerWorldX(), item.centerWorldY(), item.worldZ(), cam);

            gc.save();
            gc.setGlobalAlpha(actor.opacity());

            double shadowR = 13.0 * actor.scaleMultiplier() * zoom;
            gc.setFill(Color.rgb(0, 0, 0, 0.45));
            gc.fillOval(foot.x() - shadowR, foot.y() - shadowR * 0.48, shadowR * 2.0, shadowR * 0.96);

            if ("archon_malakor".equals(actor.archetypeId())) {
                gc.setStroke(Color.web("#f43f5e", 0.72));
                gc.setLineWidth(2.4);
                gc.strokeOval(foot.x() - shadowR * 1.15, foot.y() - shadowR * 0.56, shadowR * 2.3, shadowR * 1.12);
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
            gc.restore();
        }

        // 4. Floating volcanic ash embers across the stage
        gc.setFill(Color.web("#fbbf24", 0.45));
        for (int i = 0; i < 18; i++) {
            double px = ((i * 173.0 + t * 42.0) % vw);
            double py = vh - ((i * 97.0 + t * 55.0) % vh);
            gc.fillOval(px, py, 2.5, 2.5);
        }

        // 5. Fade-in / Fade-out curtain
        double fade = model.getFadeToBlackAlpha();
        if (fade > 0.005) {
            gc.setFill(Color.rgb(5, 6, 8, Math.max(0.0, Math.min(1.0, fade))));
            gc.fillRect(0, 0, vw, vh);
        }
    }

    private record SceneActor(
            String archetypeId,
            EntityKind kind,
            FacingDirection facing,
            ActionState actionState,
            double scaleMultiplier,
            double opacity
    ) {
    }
}
