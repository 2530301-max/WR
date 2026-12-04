package com.whatremain.javafx.ui;

import com.whatremain.javafx.asset.VisualAssetManager;
import com.whatremain.javafx.input.binding.ControlAction;
import com.whatremain.javafx.input.binding.ControlBindingsProfile;
import com.whatremain.kernel.event.GameEvent;
import com.whatremain.runtime.GameSession;
import com.whatremain.runtime.HerebosAbilityTriggeredEvent;
import com.whatremain.runtime.HerebosFinalWordsEvent;
import com.whatremain.runtime.HerebosPhaseChangedEvent;
import com.whatremain.runtime.LevelRestartedEvent;
import com.whatremain.runtime.LevelTransitionedEvent;
import com.whatremain.runtime.PlayerBuriedStatusEvent;
import com.whatremain.runtime.WorldInteractionNoticeEvent;
import com.whatremain.runtime.command.ChooseDialogueOptionCommand;
import com.whatremain.runtime.command.UseInventorySlotCommand;
import com.whatremain.runtime.snapshot.ActiveDialogueView;
import com.whatremain.runtime.snapshot.DialogueOptionView;
import com.whatremain.runtime.snapshot.EquippedItemView;
import com.whatremain.runtime.snapshot.ItemSlotView;
import com.whatremain.runtime.snapshot.PlayerHudView;
import com.whatremain.runtime.snapshot.WorldSnapshot;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

/**
 * Layer 5 screen-space JavaFX SceneGraph UI overlay stacked above the isometric world {@code Canvas}.
 *
 * <p>Uses {@code setPickOnBounds(false)} on transparent layout containers so mouse clicks on open world
 * regions pass straight through to the underlying {@code Canvas}, while clicks on inventory slots or
 * Fallout-style dialogue choices are handled cleanly by native JavaFX controls.
 */
public final class HudAndDialogueOverlay extends BorderPane {

    private static final String PANEL_STYLE =
            "-fx-background-color: rgba(16, 15, 18, 0.88);"
                    + "-fx-border-color: #6b5b45;"
                    + "-fx-border-width: 1.5;"
                    + "-fx-border-radius: 4;"
                    + "-fx-background-radius: 4;";

    private GameSession session;
    private final VisualAssetManager assets;
    private final ControlBindingsProfile bindingsProfile;

    private final Label hpLabel = new Label("Salud: 0 / 0");
    private final ProgressBar hpBar = new ProgressBar(1.0);

    private final Label staminaLabel = new Label("Vigor: 0 / 0");
    private final ProgressBar staminaBar = new ProgressBar(1.0);

    private final Label corruptionLabel = new Label("Corrupción: 0 / 0");
    private final ProgressBar corruptionBar = new ProgressBar(0.0);

    private final Label progressionLabel = new Label("Nivel 1  |  XP 0");
    private final Label campaignObjectiveLabel = new Label();
    private final Label equippedGearLabel = new Label();
    private final Label controlsHeaderLabel = new Label();
    private final Label chronicleLabel = new Label("Explora las ruinas de ceniza...");

    private final HBox inventoryBox = new HBox(8);
    private final VBox bossCard = new VBox(4);
    private final Label bossTitleLabel = new Label();
    private final ProgressBar bossHpBar = new ProgressBar(1.0);
    private final Label bossWarningLabel = new Label();
    private final Label buriedStatusLabel = new Label();
    private final VBox prophecyBanner = new VBox(6);
    private final Label prophecyTitleLabel = new Label("☠ ÚLTIMAS PALABRAS DE HEREBOS FIEL");
    private final Label prophecyTextLabel = new Label();
    private final VBox dialoguePanel = new VBox(8);
    private final Label speakerLabel = new Label();
    private final Label dialogueBodyLabel = new Label();
    private final VBox dialogueOptionsBox = new VBox(6);

    private final Deque<String> recentEvents = new ArrayDeque<>();
    private int lastInventoryHash = Integer.MIN_VALUE;
    private ActiveDialogueView lastDialogue;

    public HudAndDialogueOverlay(GameSession session, VisualAssetManager assets) {
        this(session, assets, ControlBindingsProfile.createDefault());
    }

    public HudAndDialogueOverlay(
            GameSession session,
            VisualAssetManager assets,
            ControlBindingsProfile bindingsProfile) {
        this.session = Objects.requireNonNull(session, "session");
        this.assets = Objects.requireNonNull(assets, "assets");
        this.bindingsProfile = Objects.requireNonNull(bindingsProfile, "bindingsProfile");

        setPickOnBounds(false);
        setPadding(new Insets(14));

        HBox topRow = buildTopHudBar();
        VBox bottomStack = buildBottomOverlayStack();

        setTop(topRow);
        setBottom(bottomStack);
        refreshControlsLegend();
    }

    public void setSession(GameSession session) {
        this.session = Objects.requireNonNull(session, "session");
        this.lastInventoryHash = Integer.MIN_VALUE;
        this.lastDialogue = null;
        this.recentEvents.clear();
        this.chronicleLabel.setText("Explora las ruinas de ceniza...");
        this.dialoguePanel.setVisible(false);
        this.dialoguePanel.setManaged(false);
        this.dialogueOptionsBox.getChildren().clear();
        this.bossCard.setVisible(false);
        this.bossCard.setManaged(false);
        this.buriedStatusLabel.setVisible(false);
        this.buriedStatusLabel.setManaged(false);
        this.prophecyBanner.setVisible(false);
        this.prophecyBanner.setManaged(false);
        refreshControlsLegend();
    }

    public void refreshControlsLegend() {
        String moveKeys = bindingsProfile.get(ControlAction.MOVE_UP).formattedKeyEs()
                + "/" + bindingsProfile.get(ControlAction.MOVE_LEFT).formattedKeyEs()
                + "/" + bindingsProfile.get(ControlAction.MOVE_DOWN).formattedKeyEs()
                + "/" + bindingsProfile.get(ControlAction.MOVE_RIGHT).formattedKeyEs();
        String skillKey = bindingsProfile.get(ControlAction.USE_CLASS_ABILITY).formattedKeyEs();
        String interactKey = bindingsProfile.get(ControlAction.INTERACT_CONFIRM).formattedKeyEs();
        String camKey = bindingsProfile.get(ControlAction.CENTER_CAMERA).formattedKeyEs();
        String reloadKey = bindingsProfile.get(ControlAction.RELOAD_ASSETS).formattedKeyEs();
        String pauseKey = bindingsProfile.get(ControlAction.PAUSE_MENU).formattedKeyEs();
        controlsHeaderLabel.setText(
                "Clic Izq: Mover / Atacar / Hablar   •   " + moveKeys + ": Mover\n"
                        + "[" + skillKey + "] Habilidad   •   [" + interactKey + "] Interactuar   •   ["
                        + camKey + "] Centrar   •   [" + reloadKey + "] Assets   •   [" + pauseKey + "] Guardar/Menú");
    }

    public void updateFromSnapshot(WorldSnapshot snapshot, List<GameEvent> frameEvents) {
        if (frameEvents != null && !frameEvents.isEmpty()) {
            for (GameEvent event : frameEvents) {
                if (event instanceof HerebosFinalWordsEvent finalWords) {
                    pushEventLog("☠ Herebos Fiel: " + finalWords.laughAndWarningEs());
                    prophecyTextLabel.setText(finalWords.laughAndWarningEs());
                    prophecyBanner.setManaged(true);
                    prophecyBanner.setVisible(true);
                } else if (event instanceof HerebosPhaseChangedEvent phaseEv) {
                    pushEventLog(phaseEv.announcementEs());
                } else if (event instanceof HerebosAbilityTriggeredEvent hab) {
                    if (!"golden_cage_lock".equals(hab.abilityId())) {
                        pushEventLog("✦ Herebos Fiel: " + hab.abilityNameEs());
                    }
                } else if (event instanceof PlayerBuriedStatusEvent buriedEv) {
                    if (buriedEv.buried()) {
                        pushEventLog("⛓ Enterrado en oro por " + buriedEv.sourceAbilityEs());
                    }
                } else if (event instanceof WorldInteractionNoticeEvent notice) {
                    pushEventLog(notice.messageEs());
                } else if (event instanceof LevelRestartedEvent lr) {
                    pushEventLog("☠ Nivel reiniciado: " + lr.levelTitle());
                } else if (event instanceof LevelTransitionedEvent lt) {
                    pushEventLog("⟁ " + lt.levelTitle());
                } else {
                    pushEventLog(event.toString());
                }
            }
            chronicleLabel.setText(String.join("\n", recentEvents));
        }

        if (snapshot == null || snapshot.playerHud() == null) {
            return;
        }
        PlayerHudView hud = snapshot.playerHud();

        hpLabel.setText("SALUD  " + hud.hp() + " / " + hud.maxHp());
        hpBar.setProgress(safeRatio(hud.hp(), hud.maxHp()));

        staminaLabel.setText("VIGOR  " + hud.stamina() + " / " + hud.maxStamina());
        staminaBar.setProgress(safeRatio(hud.stamina(), hud.maxStamina()));

        corruptionLabel.setText("CORRUPCIÓN  " + hud.corruption() + " / " + hud.maxCorruption());
        corruptionBar.setProgress(safeRatio(hud.corruption(), hud.maxCorruption()));

        progressionLabel.setText(hud.className() + " Nv. " + hud.level()
                + "   •   XP " + hud.xp()
                + "   •   Mapa " + hud.campaignLevel() + "/" + hud.totalCampaignLevels());

        if (hud.campaignCompleted()) {
            campaignObjectiveLabel.setText("★ GAME OVER — FIN DE LA DEMO");
            campaignObjectiveLabel.setStyle("-fx-text-fill: #fde047; -fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-font-weight: bold;");
        } else if (hud.levelTitle().contains("Herebos Fiel") && hud.livingEnemies() == 0) {
            campaignObjectiveLabel.setText("✦ ¡Herebos Fiel derrotado!\nToca el Portal de Salida en el centro para terminar");
            campaignObjectiveLabel.setStyle("-fx-text-fill: #fde047; -fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-font-weight: bold;");
        } else {
            campaignObjectiveLabel.setText(hud.levelTitle()
                    + "\nGlifos: " + hud.collectedGlyphs() + "/" + hud.requiredGlyphs()
                    + "   •   Hostiles vivos: " + hud.livingEnemies());
            campaignObjectiveLabel.setStyle("-fx-text-fill: #93c5fd; -fx-font-family: 'Consolas'; -fx-font-size: 10.5px;");
        }

        if (hud.equippedItems() != null && !hud.equippedItems().isEmpty()) {
            StringBuilder gearSb = new StringBuilder();
            for (int i = 0; i < hud.equippedItems().size(); i++) {
                EquippedItemView eq = hud.equippedItems().get(i);
                if (i > 0) {
                    gearSb.append('\n');
                }
                gearSb.append(eq.slotLabelEs()).append(": ").append(eq.displayName());
            }
            equippedGearLabel.setText(gearSb.toString());
        } else {
            equippedGearLabel.setText("Equipo: Sin piezas equipadas");
        }

        refreshInventorySlotsIfChanged(hud.inventory());
        refreshDialoguePanelIfChanged(hud.activeDialogue());
        refreshBossAndStatusOverlays(hud);
    }

    private void refreshBossAndStatusOverlays(PlayerHudView hud) {
        boolean showBoss = hud.activeBossName() != null && !hud.activeBossName().isBlank() && hud.activeBossHp() > 0;
        bossCard.setVisible(showBoss);
        bossCard.setManaged(showBoss);
        if (showBoss) {
            String phaseText = hud.activeBossPhase() >= 2 ? "FASE II — SOFOCACIÓN DORADA" : "FASE I — JAULAS DE ORO";
            bossTitleLabel.setText("⚔ " + hud.activeBossName() + "  [" + phaseText + "]  "
                    + hud.activeBossHp() + " / " + hud.activeBossMaxHp());
            bossHpBar.setProgress(safeRatio(hud.activeBossHp(), hud.activeBossMaxHp()));
            String accent = hud.activeBossPhase() >= 2 ? "#f59e0b" : "#eab308";
            bossHpBar.setStyle("-fx-accent: " + accent + "; -fx-control-inner-background: #211c16;");

            String banner = hud.activeBossAbilityBannerEs();
            boolean hasWarning = banner != null && !banner.isBlank();
            bossWarningLabel.setVisible(hasWarning);
            bossWarningLabel.setManaged(hasWarning);
            if (hasWarning) {
                bossWarningLabel.setText(banner);
            }
        }

        boolean buried = hud.playerBuried() && hud.playerBuriedSecondsRemaining() > 0.0;
        buriedStatusLabel.setVisible(buried);
        buriedStatusLabel.setManaged(buried);
        if (buried) {
            buriedStatusLabel.setText(String.format(
                    java.util.Locale.ROOT,
                    "⛓ ENTERRADO EN ORO — Sofocación Dorada (%.1f s)",
                    hud.playerBuriedSecondsRemaining()));
        }
    }

    /**
     * Forces inventory slot icons to rebuild after {@code F5} asset reload and records a status note.
     */
    public void onAssetsReloaded() {
        this.lastInventoryHash = Integer.MIN_VALUE;
        pushEventLog("Assets visuales recargados desde ./assets/ (F5)");
        chronicleLabel.setText(String.join("\n", recentEvents));
    }

    private HBox buildTopHudBar() {
        VBox survivorCard = new VBox(5);
        survivorCard.setStyle(PANEL_STYLE);
        survivorCard.setPadding(new Insets(10, 14, 10, 14));
        survivorCard.setPrefWidth(290);

        styleStatRow(hpLabel, hpBar, "#dc2626");
        styleStatRow(staminaLabel, staminaBar, "#d97706");
        styleStatRow(corruptionLabel, corruptionBar, "#9333ea");
        progressionLabel.setStyle("-fx-text-fill: #d6c8b4; -fx-font-family: 'Consolas'; -fx-font-size: 11px;");
        equippedGearLabel.setWrapText(true);
        equippedGearLabel.setStyle("-fx-text-fill: #c7b89c; -fx-font-family: 'Consolas'; -fx-font-size: 10.5px;");

        campaignObjectiveLabel.setWrapText(true);
        survivorCard.getChildren().addAll(
                hpLabel, hpBar,
                staminaLabel, staminaBar,
                corruptionLabel, corruptionBar,
                progressionLabel,
                campaignObjectiveLabel,
                equippedGearLabel);

        VBox legendAndLogCard = new VBox(5);
        legendAndLogCard.setStyle(PANEL_STYLE);
        legendAndLogCard.setPadding(new Insets(10, 14, 10, 14));
        legendAndLogCard.setMaxWidth(420);

        controlsHeaderLabel.setStyle("-fx-text-fill: #e8dcc8; -fx-font-family: 'Consolas'; -fx-font-size: 11px;");
        controlsHeaderLabel.setWrapText(true);

        chronicleLabel.setWrapText(true);
        chronicleLabel.setStyle("-fx-text-fill: #9ca3af; -fx-font-family: 'Consolas'; -fx-font-size: 11px;");
        legendAndLogCard.getChildren().addAll(controlsHeaderLabel, chronicleLabel);

        Region spacerLeft = new Region();
        spacerLeft.setMouseTransparent(true);
        HBox.setHgrow(spacerLeft, Priority.ALWAYS);

        bossCard.setStyle(
                "-fx-background-color: rgba(28, 20, 12, 0.92);"
                        + "-fx-border-color: #eab308;"
                        + "-fx-border-width: 1.5;"
                        + "-fx-border-radius: 5;"
                        + "-fx-background-radius: 5;");
        bossCard.setPadding(new Insets(8, 14, 8, 14));
        bossCard.setPrefWidth(360);
        bossCard.setAlignment(Pos.CENTER);
        bossCard.setMouseTransparent(true);
        bossCard.setVisible(false);
        bossCard.setManaged(false);
        bossTitleLabel.setStyle("-fx-text-fill: #fde047; -fx-font-family: 'Consolas'; -fx-font-size: 11.5px; -fx-font-weight: bold;");
        bossHpBar.setPrefWidth(320);
        bossHpBar.setPrefHeight(11);
        bossWarningLabel.setStyle("-fx-text-fill: #fed7aa; -fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-font-weight: bold;");
        bossWarningLabel.setWrapText(true);
        bossWarningLabel.setVisible(false);
        bossWarningLabel.setManaged(false);
        bossCard.getChildren().addAll(bossTitleLabel, bossHpBar, bossWarningLabel);

        Region spacerRight = new Region();
        spacerRight.setMouseTransparent(true);
        HBox.setHgrow(spacerRight, Priority.ALWAYS);

        HBox topBar = new HBox(12, survivorCard, spacerLeft, bossCard, spacerRight, legendAndLogCard);
        topBar.setPickOnBounds(false);
        return topBar;
    }

    private VBox buildBottomOverlayStack() {
        dialoguePanel.setStyle(
                "-fx-background-color: rgba(20, 17, 15, 0.95);"
                        + "-fx-border-color: #b08d57;"
                        + "-fx-border-width: 2;"
                        + "-fx-border-radius: 5;"
                        + "-fx-background-radius: 5;");
        dialoguePanel.setPadding(new Insets(14, 18, 14, 18));
        dialoguePanel.setMaxWidth(760);
        dialoguePanel.setVisible(false);
        dialoguePanel.setManaged(false);

        speakerLabel.setStyle(
                "-fx-text-fill: #f5b942; -fx-font-family: 'Consolas'; -fx-font-size: 15px; -fx-font-weight: bold;");
        dialogueBodyLabel.setWrapText(true);
        dialogueBodyLabel.setStyle("-fx-text-fill: #f3ead8; -fx-font-family: 'Georgia'; -fx-font-size: 14px;");
        dialoguePanel.getChildren().addAll(speakerLabel, dialogueBodyLabel, dialogueOptionsBox);

        prophecyBanner.setStyle(
                "-fx-background-color: rgba(38, 12, 16, 0.96);"
                        + "-fx-border-color: #f43f5e;"
                        + "-fx-border-width: 2;"
                        + "-fx-border-radius: 5;"
                        + "-fx-background-radius: 5;");
        prophecyBanner.setPadding(new Insets(12, 18, 12, 18));
        prophecyBanner.setMaxWidth(760);
        prophecyBanner.setVisible(false);
        prophecyBanner.setManaged(false);
        prophecyTitleLabel.setStyle(
                "-fx-text-fill: #fda4af; -fx-font-family: 'Consolas'; -fx-font-size: 13px; -fx-font-weight: bold;");
        prophecyTextLabel.setWrapText(true);
        prophecyTextLabel.setStyle(
                "-fx-text-fill: #fef2f2; -fx-font-family: 'Georgia'; -fx-font-size: 14.5px; -fx-font-style: italic;");
        Button dismissProphecyBtn = new Button("Cerrar profecía");
        dismissProphecyBtn.setFocusTraversable(false);
        dismissProphecyBtn.setStyle(
                "-fx-background-color: #4c1d24; -fx-text-fill: #fecdd3; -fx-border-color: #fb7185;"
                        + "-fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-cursor: hand;");
        dismissProphecyBtn.setOnAction(e -> {
            prophecyBanner.setVisible(false);
            prophecyBanner.setManaged(false);
        });
        prophecyBanner.getChildren().addAll(prophecyTitleLabel, prophecyTextLabel, dismissProphecyBtn);

        inventoryBox.setAlignment(Pos.CENTER);
        inventoryBox.setPickOnBounds(false);

        buriedStatusLabel.setStyle(
                "-fx-background-color: rgba(69, 26, 3, 0.94);"
                        + "-fx-text-fill: #fef08a;"
                        + "-fx-border-color: #fbbf24;"
                        + "-fx-border-width: 1.5;"
                        + "-fx-border-radius: 4;"
                        + "-fx-background-radius: 4;"
                        + "-fx-padding: 6 14 6 14;"
                        + "-fx-font-family: 'Consolas';"
                        + "-fx-font-size: 12px;"
                        + "-fx-font-weight: bold;");
        buriedStatusLabel.setVisible(false);
        buriedStatusLabel.setManaged(false);

        VBox bottomStack = new VBox(10, prophecyBanner, dialoguePanel, buriedStatusLabel, inventoryBox);
        bottomStack.setAlignment(Pos.BOTTOM_CENTER);
        bottomStack.setPickOnBounds(false);
        return bottomStack;
    }

    private void refreshInventorySlotsIfChanged(List<ItemSlotView> slots) {
        int hash = Objects.hashCode(slots);
        if (hash == lastInventoryHash) {
            return;
        }
        lastInventoryHash = hash;
        inventoryBox.getChildren().clear();

        int displayCount = Math.max(6, slots != null ? slots.size() : 0);
        for (int i = 0; i < displayCount; i++) {
            ItemSlotView slot = findSlot(slots, i);
            Button btn = createSlotButton(i, slot);
            inventoryBox.getChildren().add(btn);
        }
    }

    private Button createSlotButton(int index, ItemSlotView slot) {
        String keyLabel = "[" + (index + 1) + "] ";
        String text = (slot == null || slot.quantity() <= 0)
                ? keyLabel + "Vacío"
                : keyLabel + slot.displayName() + " x" + slot.quantity();

        Button btn = new Button(text);
        btn.setFocusTraversable(false);
        if (slot != null && slot.quantity() > 0 && slot.itemId() != null) {
            ImageView iconView = new ImageView(assets.resolveItemIcon(slot.itemId()));
            iconView.setFitWidth(18);
            iconView.setFitHeight(18);
            btn.setGraphic(iconView);
        }

        boolean activeUsable = slot != null && slot.usable() && slot.quantity() > 0;
        btn.setDisable(!activeUsable);
        btn.setStyle(activeUsable
                ? "-fx-background-color: #262220; -fx-text-fill: #f3ead8; -fx-border-color: #8c7353;"
                + "-fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-cursor: hand;"
                : "-fx-background-color: #171516; -fx-text-fill: #6b7280; -fx-border-color: #3f3a36;"
                + "-fx-font-family: 'Consolas'; -fx-font-size: 11px;");

        if (activeUsable) {
            int slotIdx = slot.slotIndex();
            btn.setOnAction(e -> session.submit(new UseInventorySlotCommand(slotIdx)));
        }
        return btn;
    }

    private void refreshDialoguePanelIfChanged(ActiveDialogueView dialogue) {
        if (Objects.equals(dialogue, lastDialogue)) {
            return;
        }
        lastDialogue = dialogue;

        if (dialogue == null) {
            dialoguePanel.setVisible(false);
            dialoguePanel.setManaged(false);
            dialogueOptionsBox.getChildren().clear();
            return;
        }

        speakerLabel.setText("❖ " + dialogue.speakerName());
        dialogueBodyLabel.setText(dialogue.text());
        dialogueOptionsBox.getChildren().clear();

        List<DialogueOptionView> options = dialogue.options();
        if (options != null) {
            for (int i = 0; i < options.size(); i++) {
                DialogueOptionView opt = options.get(i);
                Button optBtn = new Button((i + 1) + ". " + opt.label());
                optBtn.setMaxWidth(Double.MAX_VALUE);
                optBtn.setAlignment(Pos.CENTER_LEFT);
                optBtn.setFocusTraversable(false);
                optBtn.setDisable(!opt.available());
                optBtn.setStyle(opt.available()
                        ? "-fx-background-color: #2b241d; -fx-text-fill: #f7deb0; -fx-border-color: #7c6240;"
                        + "-fx-font-family: 'Consolas'; -fx-font-size: 12px; -fx-cursor: hand;"
                        : "-fx-background-color: #1c1917; -fx-text-fill: #6b7280; -fx-border-color: #38322e;"
                        + "-fx-font-family: 'Consolas'; -fx-font-size: 12px;");
                String optionId = opt.optionId();
                optBtn.setOnAction(e -> session.submit(new ChooseDialogueOptionCommand(optionId)));
                dialogueOptionsBox.getChildren().add(optBtn);
            }
        }

        dialoguePanel.setManaged(true);
        dialoguePanel.setVisible(true);
    }

    private void pushEventLog(String raw) {
        if (raw == null || raw.isBlank()) {
            return;
        }
        String compact = raw.length() > 58 ? raw.substring(0, 55) + "..." : raw;
        recentEvents.addFirst("• " + compact);
        while (recentEvents.size() > 3) {
            recentEvents.removeLast();
        }
    }

    private static ItemSlotView findSlot(List<ItemSlotView> slots, int slotIndex) {
        if (slots == null) {
            return null;
        }
        for (ItemSlotView s : slots) {
            if (s.slotIndex() == slotIndex) {
                return s;
            }
        }
        return null;
    }

    private static void styleStatRow(Label label, ProgressBar bar, String accentHex) {
        label.setStyle("-fx-text-fill: #ece2d0; -fx-font-family: 'Consolas'; -fx-font-size: 11px; -fx-font-weight: bold;");
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setPrefHeight(11);
        bar.setStyle("-fx-accent: " + accentHex + "; -fx-control-inner-background: #1f1d20;");
    }

    private static double safeRatio(int value, int max) {
        if (max <= 0) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, (double) value / max));
    }
}
