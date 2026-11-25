package com.whatremain.javafx.ui;

import com.whatremain.javafx.asset.VisualAssetManager;
import com.whatremain.kernel.event.GameEvent;
import com.whatremain.runtime.GameSession;
import com.whatremain.runtime.command.ChooseDialogueOptionCommand;
import com.whatremain.runtime.command.UseInventorySlotCommand;
import com.whatremain.runtime.snapshot.ActiveDialogueView;
import com.whatremain.runtime.snapshot.DialogueOptionView;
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

    private final GameSession session;
    private final VisualAssetManager assets;

    private final Label hpLabel = new Label("Salud: 0 / 0");
    private final ProgressBar hpBar = new ProgressBar(1.0);

    private final Label staminaLabel = new Label("Vigor: 0 / 0");
    private final ProgressBar staminaBar = new ProgressBar(1.0);

    private final Label corruptionLabel = new Label("Corrupción: 0 / 0");
    private final ProgressBar corruptionBar = new ProgressBar(0.0);

    private final Label progressionLabel = new Label("Nivel 1  |  XP 0");
    private final Label chronicleLabel = new Label("Explora las ruinas de ceniza...");

    private final HBox inventoryBox = new HBox(8);
    private final VBox dialoguePanel = new VBox(8);
    private final Label speakerLabel = new Label();
    private final Label dialogueBodyLabel = new Label();
    private final VBox dialogueOptionsBox = new VBox(6);

    private final Deque<String> recentEvents = new ArrayDeque<>();
    private int lastInventoryHash = Integer.MIN_VALUE;
    private ActiveDialogueView lastDialogue;

    public HudAndDialogueOverlay(GameSession session, VisualAssetManager assets) {
        this.session = Objects.requireNonNull(session, "session");
        this.assets = Objects.requireNonNull(assets, "assets");

        setPickOnBounds(false);
        setPadding(new Insets(14));

        HBox topRow = buildTopHudBar();
        VBox bottomStack = buildBottomOverlayStack();

        setTop(topRow);
        setBottom(bottomStack);
    }

    public void updateFromSnapshot(WorldSnapshot snapshot, List<GameEvent> frameEvents) {
        if (frameEvents != null && !frameEvents.isEmpty()) {
            for (GameEvent event : frameEvents) {
                pushEventLog(event.toString());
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

        progressionLabel.setText("Superviviente Nv. " + hud.level()
                + "   •   XP " + hud.xp()
                + "   •   Tick #" + snapshot.tickNumber());

        refreshInventorySlotsIfChanged(hud.inventory());
        refreshDialoguePanelIfChanged(hud.activeDialogue());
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

        survivorCard.getChildren().addAll(
                hpLabel, hpBar,
                staminaLabel, staminaBar,
                corruptionLabel, corruptionBar,
                progressionLabel);

        VBox legendAndLogCard = new VBox(5);
        legendAndLogCard.setStyle(PANEL_STYLE);
        legendAndLogCard.setPadding(new Insets(10, 14, 10, 14));
        legendAndLogCard.setMaxWidth(360);

        Label controlsHeader = new Label(
                "Clic Izq: Mover / Atacar / Hablar   •   WASD: Mover\n"
                        + "Clic Der: Paneo   •   Rueda: Zoom   •   1-8: Ítem / Diálogo   •   Espacio: Centrar");
        controlsHeader.setStyle("-fx-text-fill: #e8dcc8; -fx-font-family: 'Consolas'; -fx-font-size: 11px;");

        chronicleLabel.setWrapText(true);
        chronicleLabel.setStyle("-fx-text-fill: #9ca3af; -fx-font-family: 'Consolas'; -fx-font-size: 11px;");
        legendAndLogCard.getChildren().addAll(controlsHeader, chronicleLabel);

        Region spacer = new Region();
        spacer.setMouseTransparent(true);
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox topBar = new HBox(12, survivorCard, spacer, legendAndLogCard);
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

        inventoryBox.setAlignment(Pos.CENTER);
        inventoryBox.setPickOnBounds(false);

        VBox bottomStack = new VBox(10, dialoguePanel, inventoryBox);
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
