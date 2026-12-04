package com.whatremain.javafx.ui.screens;

import com.whatremain.javafx.asset.SpriteFrame;
import com.whatremain.javafx.asset.VisualAssetManager;
import com.whatremain.javafx.input.binding.ControlAction;
import com.whatremain.javafx.input.binding.ControlBindingsProfile;
import com.whatremain.javafx.input.binding.GamepadButton;
import com.whatremain.javafx.iso.Camera2D;
import com.whatremain.javafx.iso.IsometricProjection;
import com.whatremain.javafx.iso.ScreenPoint;
import com.whatremain.runtime.CharacterClassId;
import com.whatremain.runtime.snapshot.CharacterClassView;
import com.whatremain.runtime.snapshot.CharacterStatsBarView;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.StartingSkillView;
import javafx.animation.AnimationTimer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Screen 3 — ARPG Character Selection ({@code Mago}, {@code Paladín}, {@code Ladrón}).
 *
 * <p>Displays illustrated portraits, lore descriptions, comparable 0..100 stat bars, starting skill details,
 * and a live 60 FPS interactive isometric pedestal {@link Canvas} where the hero can be rotated across all
 * 8 compass directions ({@code Q/E} or {@code LB/RB}) and preview their starting skill ({@code F} or {@code Botón X})
 * prior to confirming selection and launching {@code GameSession.createNewSession(classId)}.
 */
public final class CharacterSelectionScreen implements NavigableArpgScreen {

    private final CharacterSelectionModel model;
    private final VisualAssetManager assets;
    private final ControlBindingsProfile bindingsProfile;
    private final Consumer<CharacterClassId> onConfirmClass;
    private final Runnable onBackToMenu;

    private final BorderPane root = new BorderPane();
    private final List<VBox> classCards = new ArrayList<>();
    private final DropShadow focusGlow = ArpgUiTheme.createFocusGlow();

    // Dynamic center detail labels & stat bars
    private final Label selectedTitleLabel = new Label();
    private final Label selectedRoleLabel = new Label();
    private final Label descriptionLabel = new Label();
    private final Label baseVitalsBadge = new Label();

    private final ProgressBar vitalityBar = new ProgressBar(0);
    private final Label vitalityValue = new Label();
    private final ProgressBar physPowerBar = new ProgressBar(0);
    private final Label physPowerValue = new Label();
    private final ProgressBar magicPowerBar = new ProgressBar(0);
    private final Label magicPowerValue = new Label();
    private final ProgressBar defenseBar = new ProgressBar(0);
    private final Label defenseValue = new Label();
    private final ProgressBar agilityBar = new ProgressBar(0);
    private final Label agilityValue = new Label();
    private final ProgressBar critBar = new ProgressBar(0);
    private final Label critValue = new Label();

    private final Label skillNameLabel = new Label();
    private final Label skillMetaLabel = new Label();
    private final Label skillDescLabel = new Label();
    private final Label loadoutLabel = new Label();

    // Right live isometric preview
    private final Canvas previewCanvas = new Canvas(280, 235);
    private final Label previewStatusLabel = new Label();
    private final Button confirmButton = new Button();
    private final Button backButton = new Button();

    private final AnimationTimer previewTimer;

    public CharacterSelectionScreen(
            List<CharacterClassView> availableClasses,
            VisualAssetManager assets,
            ControlBindingsProfile bindingsProfile,
            Consumer<CharacterClassId> onConfirmClass,
            Runnable onBackToMenu) {
        this.model = new CharacterSelectionModel(availableClasses);
        this.assets = Objects.requireNonNull(assets, "assets");
        this.bindingsProfile = Objects.requireNonNull(bindingsProfile, "bindingsProfile");
        this.onConfirmClass = Objects.requireNonNull(onConfirmClass, "onConfirmClass");
        this.onBackToMenu = Objects.requireNonNull(onBackToMenu, "onBackToMenu");

        buildLayout();
        this.previewTimer = new AnimationTimer() {
            private long lastTickNanos = -1L;

            @Override
            public void handle(long now) {
                if (lastTickNanos < 0L || (now - lastTickNanos) >= 16_000_000L) {
                    lastTickNanos = now;
                    model.advancePreviewTick();
                }
                renderIsometricPreview();
            }
        };
    }

    public CharacterSelectionModel getModel() {
        return model;
    }

    @Override
    public Region getRoot() {
        return root;
    }

    @Override
    public void onShow() {
        model.setFocusZone(CharacterSelectionModel.FocusZone.CLASS_CARDS);
        refreshUiFromModel();
        renderIsometricPreview();
        previewTimer.start();
    }

    @Override
    public void onHide() {
        previewTimer.stop();
    }

    @Override
    public boolean handleKeyPressed(KeyEvent event) {
        KeyCode code = event.getCode();
        UiNavInput mapped = switch (code) {
            case LEFT, A -> UiNavInput.LEFT;
            case RIGHT, D -> UiNavInput.RIGHT;
            case UP, W -> UiNavInput.UP;
            case DOWN, S -> UiNavInput.DOWN;
            case TAB -> event.isShiftDown() ? UiNavInput.PREV_FOCUS : UiNavInput.NEXT_FOCUS;
            case Q -> UiNavInput.ROTATE_CCW;
            case E -> UiNavInput.ROTATE_CW;
            case F -> UiNavInput.SECONDARY_ACTION;
            case ENTER, SPACE -> UiNavInput.CONFIRM;
            case ESCAPE, BACK_SPACE -> UiNavInput.CANCEL;
            default -> null;
        };
        if (mapped == null) {
            return false;
        }
        dispatchNav(mapped);
        return true;
    }

    @Override
    public boolean handleGamepadButton(GamepadButton button) {
        return UiNavInput.fromGamepad(button).map(nav -> {
            dispatchNav(nav);
            return true;
        }).orElse(false);
    }

    private void dispatchNav(UiNavInput nav) {
        boolean confirmed = model.handleNavInput(nav, onBackToMenu);
        refreshUiFromModel();
        if (confirmed) {
            onConfirmClass.accept(model.selectedClassId());
        }
    }

    private void buildLayout() {
        root.setStyle(ArpgUiTheme.ROOT_BACKGROUND_STYLE);

        Label title = new Label("SELECCIÓN DE PERSONAJE");
        title.setStyle(ArpgUiTheme.TITLE_STYLE);
        Label subtitle = new Label(
                "Elige tu arquetipo, inspecciona sus estadísticas y previsualiza su estilo antes de entrar en las ruinas");
        subtitle.setStyle(ArpgUiTheme.SUBTITLE_STYLE);
        VBox header = new VBox(4, title, subtitle);
        header.setAlignment(Pos.CENTER);
        header.setPadding(new Insets(16, 24, 8, 24));
        root.setTop(header);

        // 1. Left Column: Selectable Class Cards (Mago, Paladín, Ladrón)
        HBox cardsRow = new HBox(10);
        cardsRow.setAlignment(Pos.CENTER);
        List<CharacterClassView> classes = model.getClasses();
        for (int i = 0; i < classes.size(); i++) {
            final int cardIdx = i;
            CharacterClassView cls = classes.get(i);
            VBox card = buildClassCard(cls, cardIdx);
            classCards.add(card);
            cardsRow.getChildren().add(card);
        }
        VBox leftSelectorPane = new VBox(10);
        Label rosterHeader = new Label("ARQUETIPOS JUGABLES  [← / →]");
        rosterHeader.setStyle(ArpgUiTheme.SECTION_HEADER_STYLE);
        leftSelectorPane.getChildren().addAll(rosterHeader, cardsRow);
        leftSelectorPane.setAlignment(Pos.TOP_CENTER);

        // 2. Center Column: Comparable Stats & Starting Skill
        VBox statsAndSkillCard = new VBox(11);
        statsAndSkillCard.setPadding(new Insets(16, 18, 16, 18));
        statsAndSkillCard.setPrefWidth(390);
        statsAndSkillCard.setMinWidth(300);
        statsAndSkillCard.setStyle(ArpgUiTheme.CARD_PANEL_STYLE);

        selectedTitleLabel.setStyle(
                "-fx-text-fill: #f5c976; -fx-font-family: 'Georgia'; -fx-font-size: 22px; -fx-font-weight: bold;");
        selectedRoleLabel.setStyle("-fx-text-fill: #d6b887; -fx-font-family: 'Consolas'; -fx-font-size: 12px;");
        descriptionLabel.setWrapText(true);
        descriptionLabel.setStyle(ArpgUiTheme.BODY_TEXT_STYLE);
        baseVitalsBadge.setStyle(
                "-fx-text-fill: #cbd5e1; -fx-font-family: 'Consolas'; -fx-font-size: 12px;"
                        + "-fx-background-color: rgba(28, 25, 34, 0.85); -fx-padding: 6 10 6 10;"
                        + "-fx-border-color: #4b4136; -fx-border-radius: 3;");

        Label statsHeader = new Label("ESTADÍSTICAS BASE COMPARABLES (0–100)");
        statsHeader.setStyle(ArpgUiTheme.SECTION_HEADER_STYLE);

        VBox barsBox = new VBox(6,
                ArpgUiTheme.buildComparableStatRow("Vitalidad", vitalityBar, vitalityValue, "#dc2626"),
                ArpgUiTheme.buildComparableStatRow("Poder Físico", physPowerBar, physPowerValue, "#ea580c"),
                ArpgUiTheme.buildComparableStatRow("Poder Mágico", magicPowerBar, magicPowerValue, "#a855f7"),
                ArpgUiTheme.buildComparableStatRow("Defensa", defenseBar, defenseValue, "#eab308"),
                ArpgUiTheme.buildComparableStatRow("Agilidad", agilityBar, agilityValue, "#10b981"),
                ArpgUiTheme.buildComparableStatRow("Crítico", critBar, critValue, "#38bdf8"));

        VBox skillCard = new VBox(5);
        skillCard.setPadding(new Insets(10, 12, 10, 12));
        skillCard.setStyle("-fx-background-color: rgba(28, 22, 32, 0.92);"
                + "-fx-border-color: #8c6f46; -fx-border-width: 1.3; -fx-border-radius: 4; -fx-background-radius: 4;");
        skillNameLabel.setStyle(
                "-fx-text-fill: #fde68a; -fx-font-family: 'Georgia'; -fx-font-size: 15px; -fx-font-weight: bold;");
        skillMetaLabel.setStyle("-fx-text-fill: #93c5fd; -fx-font-family: 'Consolas'; -fx-font-size: 11.5px;");
        skillDescLabel.setWrapText(true);
        skillDescLabel.setStyle("-fx-text-fill: #e2d9c8; -fx-font-family: 'Georgia'; -fx-font-size: 12.5px;");
        skillCard.getChildren().addAll(skillNameLabel, skillMetaLabel, skillDescLabel);

        VBox loadoutCard = new VBox(4);
        loadoutCard.setPadding(new Insets(8, 12, 8, 12));
        loadoutCard.setStyle("-fx-background-color: rgba(20, 22, 28, 0.90);"
                + "-fx-border-color: #5b4d3b; -fx-border-width: 1.2; -fx-border-radius: 4; -fx-background-radius: 4;");
        Label loadoutHeader = new Label("EQUIPAMIENTO INICIAL");
        loadoutHeader.setStyle("-fx-text-fill: #d6b887; -fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-font-weight: bold;");
        loadoutLabel.setWrapText(true);
        loadoutLabel.setStyle("-fx-text-fill: #d4cab8; -fx-font-family: 'Consolas'; -fx-font-size: 11px;");
        loadoutCard.getChildren().addAll(loadoutHeader, loadoutLabel);

        statsAndSkillCard.getChildren().addAll(
                selectedTitleLabel, selectedRoleLabel, descriptionLabel, baseVitalsBadge,
                statsHeader, barsBox, skillCard, loadoutCard);

        // 3. Right Column: Live Isometric Preview Canvas + Confirm / Back Buttons
        VBox previewCard = new VBox(10);
        previewCard.setPadding(new Insets(14));
        previewCard.setPrefWidth(300);
        previewCard.setMinWidth(260);
        previewCard.setAlignment(Pos.TOP_CENTER);
        previewCard.setStyle(ArpgUiTheme.CARD_PANEL_STYLE);

        Label previewHeader = new Label("PREVISUALIZACIÓN EN VIVO");
        previewHeader.setStyle(ArpgUiTheme.SECTION_HEADER_STYLE);

        previewStatusLabel.setStyle(ArpgUiTheme.MONO_MUTED_STYLE);
        Label previewControlsHint = new Label("[Q / E] Rotar héroe   •   [F] Probar habilidad");
        previewControlsHint.setStyle("-fx-text-fill: #d6c8b4; -fx-font-family: 'Consolas'; -fx-font-size: 11.5px;");

        confirmButton.setMaxWidth(Double.MAX_VALUE);
        confirmButton.setPrefHeight(44);
        confirmButton.setFocusTraversable(false);
        confirmButton.setOnMouseEntered(e -> {
            model.setFocusZone(CharacterSelectionModel.FocusZone.CONFIRM_BUTTON);
            refreshUiFromModel();
        });
        confirmButton.setOnAction(e -> onConfirmClass.accept(model.selectedClassId()));

        backButton.setMaxWidth(Double.MAX_VALUE);
        backButton.setPrefHeight(38);
        backButton.setFocusTraversable(false);
        backButton.setOnMouseEntered(e -> {
            model.setFocusZone(CharacterSelectionModel.FocusZone.BACK_BUTTON);
            refreshUiFromModel();
        });
        backButton.setOnAction(e -> onBackToMenu.run());

        previewCard.getChildren().addAll(
                previewHeader, previewCanvas, previewStatusLabel, previewControlsHint, confirmButton, backButton);

        VBox leftAndCardsWrapper = new VBox(14, leftSelectorPane);
        leftAndCardsWrapper.setAlignment(Pos.TOP_CENTER);

        HBox mainContent = new HBox(18, leftAndCardsWrapper, statsAndSkillCard, previewCard);
        mainContent.setAlignment(Pos.CENTER);
        mainContent.setPadding(new Insets(8, 22, 14, 22));
        HBox.setHgrow(statsAndSkillCard, Priority.SOMETIMES);

        root.setCenter(mainContent);
        root.setBottom(ArpgUiTheme.buildControlHintsFooter(
                "[←/→ o A/D] Cambiar clase  •  [Q/E o LB/RB] Rotar vista  •  [F o Botón X] Probar habilidad  •  [↑/↓] Foco confirmar  •  [Enter / Botón A] Elegir / Confirmar  •  [Esc / Botón B] Volver"));
    }

    private VBox buildClassCard(CharacterClassView cls, int index) {
        ImageView portraitView = new ImageView(assets.resolveClassPortrait(cls.archetypeId()));
        portraitView.setFitWidth(108);
        portraitView.setFitHeight(126);
        portraitView.setPreserveRatio(false);

        Label name = new Label(cls.displayName());
        name.setStyle("-fx-text-fill: #f5e6c8; -fx-font-family: 'Georgia'; -fx-font-size: 16px; -fx-font-weight: bold;");

        Label role = new Label(cls.roleTitle());
        role.setWrapText(true);
        role.setAlignment(Pos.CENTER);
        role.setMaxWidth(120);
        role.setMinHeight(46);
        role.setStyle("-fx-text-fill: #bfb29c; -fx-font-family: 'Consolas'; -fx-font-size: 10.5px;");

        VBox card = new VBox(8, portraitView, name, role);
        card.setAlignment(Pos.TOP_CENTER);
        card.setPadding(new Insets(9));
        card.setPrefWidth(132);
        card.setMinWidth(116);
        card.setOnMouseClicked(e -> {
            model.selectIndex(index);
            model.setFocusZone(CharacterSelectionModel.FocusZone.CONFIRM_BUTTON);
            model.triggerSkillPreview();
            refreshUiFromModel();
        });
        return card;
    }

    private void refreshUiFromModel() {
        List<CharacterClassView> classes = model.getClasses();
        int selected = model.getSelectedIndex();
        CharacterSelectionModel.FocusZone zone = model.getFocusZone();

        for (int i = 0; i < classCards.size(); i++) {
            VBox card = classCards.get(i);
            boolean isSelected = (i == selected);
            boolean hasCardFocus = isSelected && zone == CharacterSelectionModel.FocusZone.CLASS_CARDS;
            if (isSelected) {
                card.setStyle(ArpgUiTheme.FOCUSED_CARD_PANEL_STYLE);
                card.setEffect(hasCardFocus ? focusGlow : null);
            } else {
                card.setStyle(ArpgUiTheme.CARD_PANEL_STYLE);
                card.setEffect(null);
            }
        }

        CharacterClassView cls = classes.get(selected);
        selectedTitleLabel.setText("❖ " + cls.displayName().toUpperCase());
        selectedRoleLabel.setText(cls.roleTitle());
        descriptionLabel.setText(cls.description());
        baseVitalsBadge.setText(String.format(
                "Salud Base: %d   |   Vigor Base: %d   |   Velocidad: %.1f",
                cls.baseHp(), cls.baseStamina(), cls.moveSpeed()));

        CharacterStatsBarView r = cls.ratings();
        updateBar(vitalityBar, vitalityValue, r.vitality());
        updateBar(physPowerBar, physPowerValue, r.physicalPower());
        updateBar(magicPowerBar, magicPowerValue, r.magicPower());
        updateBar(defenseBar, defenseValue, r.defense());
        updateBar(agilityBar, agilityValue, r.agility());
        updateBar(critBar, critValue, r.critical());

        StartingSkillView skill = cls.startingSkill();
        String abilityKey = bindingsProfile.get(ControlAction.USE_CLASS_ABILITY).formattedKeyEs();
        skillNameLabel.setText("✦ Habilidad Inicial: " + skill.name());
        skillMetaLabel.setText(String.format(
                "Coste: %d Vigor   •   Enfriamiento: %.1fs   •   Tecla en partida: [%s]",
                skill.staminaCost(), skill.cooldownSeconds(), abilityKey));
        skillDescLabel.setText(skill.description());
        loadoutLabel.setText(cls.startingLoadoutLines().isEmpty()
                ? "Equipo estándar de supervivencia"
                : "• " + String.join("\n• ", cls.startingLoadoutLines()));

        previewStatusLabel.setText("Orientación: " + model.getPreviewFacing().name()
                + (model.isSkillPreviewActive() ? "  •  Ejecutando habilidad" : "  •  En guardia"));

        boolean confirmFocused = zone == CharacterSelectionModel.FocusZone.CONFIRM_BUTTON;
        confirmButton.setText((confirmFocused ? "▸ " : "") + "Confirmar: " + cls.displayName());
        confirmButton.setStyle(ArpgUiTheme.arpgButtonStyle(confirmFocused, true, true));
        confirmButton.setEffect(confirmFocused ? focusGlow : null);

        boolean backFocused = zone == CharacterSelectionModel.FocusZone.BACK_BUTTON;
        backButton.setText((backFocused ? "▸ " : "") + "Volver al menú");
        backButton.setStyle(ArpgUiTheme.arpgButtonStyle(backFocused, true, false));
        backButton.setEffect(backFocused ? focusGlow : null);
    }

    private void renderIsometricPreview() {
        double w = previewCanvas.getWidth();
        double h = previewCanvas.getHeight();
        GraphicsContext gc = previewCanvas.getGraphicsContext2D();
        gc.setImageSmoothing(false);

        gc.setFill(Color.web("#0d0f14"));
        gc.fillRoundRect(0, 0, w, h, 8, 8);
        gc.setStroke(Color.web("#4b3f30"));
        gc.setLineWidth(1.4);
        gc.strokeRoundRect(0.7, 0.7, w - 1.4, h - 1.4, 8, 8);

        Camera2D previewCam = new Camera2D(w, h);
        previewCam.setZoom(1.75);
        previewCam.centerOnWorld(1.5, 1.5, 0.45);

        // Render 3x3 isometric sanctuary pedestal
        double zoom = previewCam.getZoom();
        for (int sum = 0; sum <= 4; sum++) {
            for (int r = 0; r < 3; r++) {
                int c = sum - r;
                if (c < 0 || c >= 3) {
                    continue;
                }
                int elev = (c == 1 && r == 1) ? 1 : 0;
                String terrain = (c == 1 && r == 1) ? "ancient_flagstone" : "scorched_earth";
                SpriteFrame tileFrame = assets.resolveTerrainTile(terrain, elev, false);
                ScreenPoint center = IsometricProjection.tileCenterToScreen(c, r, elev, previewCam);
                gc.drawImage(
                        tileFrame.atlasImage(),
                        tileFrame.srcX(), tileFrame.srcY(), tileFrame.srcW(), tileFrame.srcH(),
                        center.x() - tileFrame.pivotX() * zoom,
                        center.y() - tileFrame.pivotY() * zoom,
                        tileFrame.srcW() * zoom,
                        tileFrame.srcH() * zoom);
            }
        }

        CharacterClassView cls = model.selectedClass();
        Color classColor = switch (cls.classId()) {
            case MAGE -> Color.web("#c084fc");
            case PALADIN -> Color.web("#fbbf24");
            case ROGUE -> Color.web("#34d399");
        };

        ScreenPoint heroFoot = IsometricProjection.worldToScreen(1.5, 1.5, 1.0, previewCam);

        // Class runic selection ring + animated skill burst when F / Botón X is triggered
        double baseRx = 26.0;
        double baseRy = 13.0;
        gc.setStroke(classColor.deriveColor(0, 1.0, 1.0, 0.78));
        gc.setLineWidth(2.0);
        gc.strokeOval(heroFoot.x() - baseRx, heroFoot.y() - baseRy, baseRx * 2, baseRy * 2);

        if (model.isSkillPreviewActive()) {
            double pulse = ((model.getAnimationTick() % 21) / 20.0);
            double burstRx = 28.0 + pulse * 46.0;
            double burstRy = 14.0 + pulse * 23.0;
            gc.setStroke(classColor.deriveColor(0, 1.0, 1.15, 1.0 - pulse * 0.75));
            gc.setLineWidth(3.0);
            gc.strokeOval(heroFoot.x() - burstRx, heroFoot.y() - burstRy, burstRx * 2, burstRy * 2);
        }

        // Shadow + Hero Sprite at 2.1x crisp pixel scale
        gc.setFill(Color.rgb(0, 0, 0, 0.45));
        gc.fillOval(heroFoot.x() - 20, heroFoot.y() - 9, 40, 18);

        double spriteScale = 2.05;
        SpriteFrame heroFrame = assets.resolveEntitySprite(
                cls.archetypeId(),
                EntityKind.PLAYER,
                model.getPreviewFacing(),
                model.currentPreviewActionState(),
                model.getAnimationTick());
        gc.drawImage(
                heroFrame.atlasImage(),
                heroFrame.srcX(), heroFrame.srcY(), heroFrame.srcW(), heroFrame.srcH(),
                heroFoot.x() - heroFrame.pivotX() * spriteScale,
                heroFoot.y() - heroFrame.pivotY() * spriteScale,
                heroFrame.srcW() * spriteScale,
                heroFrame.srcH() * spriteScale);
    }

    private static void updateBar(ProgressBar bar, Label valueLabel, int rating) {
        int clamped = Math.max(0, Math.min(100, rating));
        bar.setProgress(clamped / 100.0);
        valueLabel.setText(Integer.toString(clamped));
    }
}
