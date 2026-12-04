package com.whatremain.javafx.ui.screens;

import com.whatremain.javafx.input.binding.ActionBinding;
import com.whatremain.javafx.input.binding.BindingConflict;
import com.whatremain.javafx.input.binding.ControlAction;
import com.whatremain.javafx.input.binding.ControlBindingsProfile;
import com.whatremain.javafx.input.binding.ControlBindingsStore;
import com.whatremain.javafx.input.binding.GamepadButton;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Screen 2 — Controls Configuration ({@code Configuración de controles}) for Keyboard and Gamepad.
 *
 * <p>Features 100% mouse-free 2D grid navigation, live key/button capture, immediate duplicate detection
 * with explicit <b>Intercambiar</b> / <b>Cancelar</b> conflict resolution, <b>Restaurar por defecto</b>,
 * and persistent saving to {@code ./config/controls.properties}.
 */
public final class ControlsConfigScreen implements NavigableArpgScreen {

    private static final ControlAction[] ACTIONS = ControlAction.values();
    private static final GamepadButton[] GAMEPAD_BUTTONS = GamepadButton.values();
    private static final int FOOTER_ROW_INDEX = ACTIONS.length;

    private final ControlBindingsProfile liveProfile;
    private final ControlBindingsProfile workingProfile;
    private final ControlBindingsStore store;
    private final Consumer<ControlBindingsProfile> onProfileApplied;
    private final Runnable onBackToMenu;

    private final BorderPane root = new BorderPane();
    private final VBox rowsContainer = new VBox(6);
    private final ScrollPane scrollPane = new ScrollPane(rowsContainer);
    private final Map<ControlAction, RowWidgets> rowWidgetsMap = new EnumMap<>(ControlAction.class);

    private final VBox conflictBanner = new VBox(10);
    private final Label conflictMessageLabel = new Label();
    private final Button swapConflictBtn = new Button();
    private final Button cancelConflictBtn = new Button();

    private final Label statusFeedbackLabel = new Label();
    private final Button restoreDefaultsBtn = new Button();
    private final Button saveChangesBtn = new Button();
    private final Button backBtn = new Button();
    private final DropShadow focusGlow = ArpgUiTheme.createFocusGlow();

    // 2D focus cursor: row in [0..ACTIONS.length], col in [0..1] for rows or [0..2] for footer
    private int focusRow = 0;
    private int focusCol = 0;

    // Capture state
    private boolean capturingKey;
    private boolean capturingGamepad;
    private int pendingGamepadPickerIndex;

    // Conflict modal state
    private BindingConflict activeConflict;
    private int conflictChoiceIndex; // 0 = Intercambiar, 1 = Cancelar

    public ControlsConfigScreen(
            ControlBindingsProfile liveProfile,
            ControlBindingsStore store,
            Consumer<ControlBindingsProfile> onProfileApplied,
            Runnable onBackToMenu) {
        this.liveProfile = Objects.requireNonNull(liveProfile, "liveProfile");
        this.workingProfile = liveProfile.copy();
        this.store = Objects.requireNonNull(store, "store");
        this.onProfileApplied = Objects.requireNonNull(onProfileApplied, "onProfileApplied");
        this.onBackToMenu = Objects.requireNonNull(onBackToMenu, "onBackToMenu");

        buildLayout();
    }

    @Override
    public Region getRoot() {
        return root;
    }

    @Override
    public void onShow() {
        workingProfile.copyFrom(liveProfile);
        capturingKey = false;
        capturingGamepad = false;
        activeConflict = null;
        focusRow = 0;
        focusCol = 0;
        setStatus("Selecciona una celda con Enter / Espacio / Botón A para reasignar su tecla o botón.", "#b8ac99");
        refreshAllVisuals();
    }

    @Override
    public boolean handleKeyPressed(KeyEvent event) {
        KeyCode code = event.getCode();

        // 1. Conflict Resolution Modal Active
        if (activeConflict != null) {
            if (code == KeyCode.LEFT || code == KeyCode.A || code == KeyCode.RIGHT || code == KeyCode.D || code == KeyCode.TAB) {
                conflictChoiceIndex = 1 - conflictChoiceIndex;
                refreshAllVisuals();
            } else if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
                executeConflictChoice();
            } else if (code == KeyCode.ESCAPE || code == KeyCode.BACK_SPACE) {
                cancelConflict();
            }
            return true;
        }

        // 2. Live Keyboard Key Capture Active
        if (capturingKey) {
            if (code == KeyCode.ESCAPE) {
                capturingKey = false;
                setStatus("Reasignación cancelada.", "#9ca3af");
                refreshAllVisuals();
                return true;
            }
            if (code == KeyCode.UNDEFINED) {
                return true;
            }
            capturingKey = false;
            applyCandidateKey(ACTIONS[focusRow], code.name());
            return true;
        }

        // 3. Live Gamepad Button Capture / Selector Active
        if (capturingGamepad) {
            if (code == KeyCode.ESCAPE || code == KeyCode.BACK_SPACE) {
                capturingGamepad = false;
                setStatus("Reasignación de mando cancelada.", "#9ca3af");
                refreshAllVisuals();
                return true;
            }
            if (code == KeyCode.LEFT || code == KeyCode.A || code == KeyCode.UP || code == KeyCode.W) {
                pendingGamepadPickerIndex =
                        (pendingGamepadPickerIndex - 1 + GAMEPAD_BUTTONS.length) % GAMEPAD_BUTTONS.length;
                refreshAllVisuals();
                return true;
            }
            if (code == KeyCode.RIGHT || code == KeyCode.D || code == KeyCode.DOWN || code == KeyCode.S) {
                pendingGamepadPickerIndex = (pendingGamepadPickerIndex + 1) % GAMEPAD_BUTTONS.length;
                refreshAllVisuals();
                return true;
            }
            if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
                capturingGamepad = false;
                applyCandidateGamepad(ACTIONS[focusRow], GAMEPAD_BUTTONS[pendingGamepadPickerIndex]);
                return true;
            }
            return true;
        }

        // 4. Standard Grid & Footer Navigation
        if (code == KeyCode.UP || code == KeyCode.W) {
            moveVertical(-1);
            return true;
        }
        if (code == KeyCode.DOWN || code == KeyCode.S) {
            moveVertical(1);
            return true;
        }
        if (code == KeyCode.LEFT || code == KeyCode.A) {
            moveHorizontal(-1);
            return true;
        }
        if (code == KeyCode.RIGHT || code == KeyCode.D) {
            moveHorizontal(1);
            return true;
        }
        if (code == KeyCode.TAB) {
            if (event.isShiftDown()) {
                moveVertical(-1);
            } else {
                focusRow = FOOTER_ROW_INDEX;
                focusCol = (focusCol + 1) % 3;
                refreshAllVisuals();
            }
            return true;
        }
        if (code == KeyCode.R) {
            restoreDefaults();
            return true;
        }
        if (code == KeyCode.F && event.isControlDown() || (code == KeyCode.S && event.isControlDown())) {
            saveChanges();
            return true;
        }
        if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
            activateFocusedCell();
            return true;
        }
        if (code == KeyCode.ESCAPE || code == KeyCode.BACK_SPACE) {
            onBackToMenu.run();
            return true;
        }
        return false;
    }

    @Override
    public boolean handleGamepadButton(GamepadButton button) {
        if (button == null) {
            return false;
        }
        if (activeConflict != null) {
            if (button == GamepadButton.DPAD_LEFT || button == GamepadButton.DPAD_RIGHT) {
                conflictChoiceIndex = 1 - conflictChoiceIndex;
                refreshAllVisuals();
            } else if (button == GamepadButton.SOUTH_A) {
                executeConflictChoice();
            } else if (button == GamepadButton.EAST_B) {
                cancelConflict();
            }
            return true;
        }

        if (capturingGamepad) {
            if (button == GamepadButton.BACK) {
                capturingGamepad = false;
                setStatus("Reasignación de mando cancelada.", "#9ca3af");
                refreshAllVisuals();
                return true;
            }
            capturingGamepad = false;
            applyCandidateGamepad(ACTIONS[focusRow], button);
            return true;
        }

        if (capturingKey) {
            if (button == GamepadButton.EAST_B) {
                capturingKey = false;
                refreshAllVisuals();
            }
            return true;
        }

        switch (button) {
            case DPAD_UP -> moveVertical(-1);
            case DPAD_DOWN -> moveVertical(1);
            case DPAD_LEFT -> moveHorizontal(-1);
            case DPAD_RIGHT -> moveHorizontal(1);
            case SOUTH_A -> activateFocusedCell();
            case EAST_B -> onBackToMenu.run();
            case NORTH_Y -> restoreDefaults();
            case START -> saveChanges();
            default -> {
            }
        }
        return true;
    }

    private void buildLayout() {
        root.setStyle(ArpgUiTheme.ROOT_BACKGROUND_STYLE);

        Label headerTitle = new Label("CONFIGURACIÓN DE CONTROLES");
        headerTitle.setStyle(ArpgUiTheme.TITLE_STYLE);
        Label headerSub = new Label(
                "Personaliza teclado y mando  •  Detección automática de colisiones  •  Guardado en config/controls.properties");
        headerSub.setStyle(ArpgUiTheme.SUBTITLE_STYLE);
        VBox headerBox = new VBox(4, headerTitle, headerSub);
        headerBox.setAlignment(Pos.CENTER);
        headerBox.setPadding(new Insets(18, 24, 10, 24));
        root.setTop(headerBox);

        // Column Titles
        HBox tableHeader = new HBox(12);
        tableHeader.setPadding(new Insets(6, 14, 6, 14));
        tableHeader.setAlignment(Pos.CENTER_LEFT);
        Label colAction = new Label("ACCIÓN DEL JUEGO");
        colAction.setPrefWidth(360);
        colAction.setStyle(ArpgUiTheme.SECTION_HEADER_STYLE);
        Label colKey = new Label("TECLADO");
        colKey.setPrefWidth(230);
        colKey.setAlignment(Pos.CENTER);
        colKey.setStyle(ArpgUiTheme.SECTION_HEADER_STYLE);
        Label colPad = new Label("MANDO / CONTROLADOR");
        colPad.setPrefWidth(260);
        colPad.setAlignment(Pos.CENTER);
        colPad.setStyle(ArpgUiTheme.SECTION_HEADER_STYLE);
        tableHeader.getChildren().addAll(colAction, colKey, colPad);

        rowsContainer.setPadding(new Insets(8));
        rowsContainer.setStyle("-fx-background-color: transparent;");

        for (int i = 0; i < ACTIONS.length; i++) {
            final int rowIndex = i;
            ControlAction action = ACTIONS[i];

            Label categoryBadge = new Label("[" + action.categoryEs() + "]");
            categoryBadge.setPrefWidth(95);
            categoryBadge.setStyle("-fx-text-fill: #c09a5b; -fx-font-family: 'Consolas'; -fx-font-size: 11px;");

            Label actionName = new Label(action.displayNameEs());
            actionName.setPrefWidth(255);
            actionName.setStyle("-fx-text-fill: #ece2d0; -fx-font-family: 'Georgia'; -fx-font-size: 14px;");

            Button keyBtn = new Button();
            keyBtn.setPrefWidth(230);
            keyBtn.setPrefHeight(34);
            keyBtn.setFocusTraversable(false);
            keyBtn.setOnMouseEntered(e -> {
                if (!isModalOrCapturing()) {
                    focusRow = rowIndex;
                    focusCol = 0;
                    refreshAllVisuals();
                }
            });
            keyBtn.setOnAction(e -> {
                if (!isModalOrCapturing()) {
                    focusRow = rowIndex;
                    focusCol = 0;
                    beginCaptureForFocusedCell();
                }
            });

            Button padBtn = new Button();
            padBtn.setPrefWidth(260);
            padBtn.setPrefHeight(34);
            padBtn.setFocusTraversable(false);
            padBtn.setOnMouseEntered(e -> {
                if (!isModalOrCapturing()) {
                    focusRow = rowIndex;
                    focusCol = 1;
                    refreshAllVisuals();
                }
            });
            padBtn.setOnAction(e -> {
                if (!isModalOrCapturing()) {
                    focusRow = rowIndex;
                    focusCol = 1;
                    beginCaptureForFocusedCell();
                }
            });

            HBox row = new HBox(12, categoryBadge, actionName, keyBtn, padBtn);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(5, 12, 5, 12));
            rowsContainer.getChildren().add(row);
            rowWidgetsMap.put(action, new RowWidgets(row, keyBtn, padBtn));
        }

        scrollPane.setFitToWidth(true);
        scrollPane.setPannable(true);
        scrollPane.setFocusTraversable(false);
        scrollPane.setStyle("-fx-background: #121015; -fx-background-color: rgba(18, 16, 21, 0.90);"
                + "-fx-border-color: #6b583f; -fx-border-width: 1.5; -fx-border-radius: 4;");

        // Inline Conflict Resolution Panel
        conflictMessageLabel.setWrapText(true);
        conflictMessageLabel.setStyle(
                "-fx-text-fill: #fecaca; -fx-font-family: 'Georgia'; -fx-font-size: 14px; -fx-font-weight: bold;");
        swapConflictBtn.setFocusTraversable(false);
        swapConflictBtn.setPrefWidth(250);
        swapConflictBtn.setOnAction(e -> {
            conflictChoiceIndex = 0;
            executeConflictChoice();
        });
        cancelConflictBtn.setFocusTraversable(false);
        cancelConflictBtn.setPrefWidth(190);
        cancelConflictBtn.setOnAction(e -> cancelConflict());

        HBox conflictBtns = new HBox(14, swapConflictBtn, cancelConflictBtn);
        conflictBtns.setAlignment(Pos.CENTER);
        conflictBanner.setAlignment(Pos.CENTER);
        conflictBanner.setPadding(new Insets(12, 18, 12, 18));
        conflictBanner.setStyle("-fx-background-color: rgba(58, 18, 22, 0.96);"
                + "-fx-border-color: #f87171; -fx-border-width: 2; -fx-border-radius: 5; -fx-background-radius: 5;");
        conflictBanner.getChildren().addAll(conflictMessageLabel, conflictBtns);
        conflictBanner.setVisible(false);
        conflictBanner.setManaged(false);

        // Footer Action Buttons + Status
        configureFooterButton(0, restoreDefaultsBtn, this::restoreDefaults);
        configureFooterButton(1, saveChangesBtn, this::saveChanges);
        configureFooterButton(2, backBtn, onBackToMenu);

        HBox footerButtons = new HBox(16, restoreDefaultsBtn, saveChangesBtn, backBtn);
        footerButtons.setAlignment(Pos.CENTER);

        statusFeedbackLabel.setAlignment(Pos.CENTER);

        VBox centerCard = new VBox(10, tableHeader, scrollPane, conflictBanner, statusFeedbackLabel, footerButtons);
        centerCard.setMaxWidth(960);
        centerCard.setAlignment(Pos.CENTER);
        centerCard.setPadding(new Insets(8, 24, 14, 24));
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        root.setCenter(centerCard);
        root.setBottom(ArpgUiTheme.buildControlHintsFooter(
                "[↑/↓/←/→] Mover celda  •  [Enter / Botón A] Reasignar  •  [R / Botón Y] Restaurar por defecto  •  [Start] Guardar  •  [Esc / Botón B] Volver"));
    }

    private void configureFooterButton(int colIndex, Button btn, Runnable action) {
        btn.setPrefWidth(250);
        btn.setPrefHeight(40);
        btn.setFocusTraversable(false);
        btn.setOnMouseEntered(e -> {
            if (!isModalOrCapturing()) {
                focusRow = FOOTER_ROW_INDEX;
                focusCol = colIndex;
                refreshAllVisuals();
            }
        });
        btn.setOnAction(e -> {
            if (!isModalOrCapturing()) {
                focusRow = FOOTER_ROW_INDEX;
                focusCol = colIndex;
                action.run();
            }
        });
    }

    private boolean isModalOrCapturing() {
        return activeConflict != null || capturingKey || capturingGamepad;
    }

    private void moveVertical(int delta) {
        int totalRows = ACTIONS.length + 1;
        focusRow = (focusRow + delta + totalRows) % totalRows;
        if (focusRow < ACTIONS.length && focusCol > 1) {
            focusCol = 1;
        }
        ensureFocusedRowVisible();
        refreshAllVisuals();
    }

    private void moveHorizontal(int delta) {
        int colsInRow = (focusRow == FOOTER_ROW_INDEX) ? 3 : 2;
        focusCol = (focusCol + delta + colsInRow) % colsInRow;
        refreshAllVisuals();
    }

    private void ensureFocusedRowVisible() {
        if (focusRow >= 0 && focusRow < ACTIONS.length && ACTIONS.length > 1) {
            double v = (double) focusRow / (ACTIONS.length - 1);
            scrollPane.setVvalue(Math.max(0.0, Math.min(1.0, v)));
        }
    }

    private void activateFocusedCell() {
        if (focusRow == FOOTER_ROW_INDEX) {
            switch (focusCol) {
                case 0 -> restoreDefaults();
                case 1 -> saveChanges();
                case 2 -> onBackToMenu.run();
                default -> {
                }
            }
            return;
        }
        beginCaptureForFocusedCell();
    }

    private void beginCaptureForFocusedCell() {
        ControlAction action = ACTIONS[focusRow];
        if (focusCol == 0) {
            capturingKey = true;
            capturingGamepad = false;
            setStatus("Pulsa la nueva tecla para «" + action.displayNameEs() + "»... [Esc para cancelar]", "#fde047");
        } else {
            capturingGamepad = true;
            capturingKey = false;
            GamepadButton current = workingProfile.get(action).gamepadButton();
            pendingGamepadPickerIndex = current.ordinal();
            setStatus("Pulsa un botón del mando o usa ←/→ + Enter para elegir botón en «"
                    + action.displayNameEs() + "»... [Esc cancelar]", "#fde047");
        }
        refreshAllVisuals();
    }

    private void applyCandidateKey(ControlAction action, String keyToken) {
        Optional<BindingConflict> conflict = workingProfile.tryBindKey(action, keyToken);
        if (conflict.isPresent()) {
            activeConflict = conflict.get();
            conflictChoiceIndex = 0;
            setStatus("Conflicto de tecla detectado — Elige Intercambiar o Cancelar.", "#fca5a5");
        } else {
            setStatus("Tecla «" + ActionBinding.formatKeyTokenEs(keyToken)
                    + "» asignada a «" + action.displayNameEs() + "» (recuerda Guardar cambios).", "#86efac");
        }
        refreshAllVisuals();
    }

    private void applyCandidateGamepad(ControlAction action, GamepadButton button) {
        Optional<BindingConflict> conflict = workingProfile.tryBindGamepad(action, button);
        if (conflict.isPresent()) {
            activeConflict = conflict.get();
            conflictChoiceIndex = 0;
            setStatus("Conflicto de botón de mando detectado — Elige Intercambiar o Cancelar.", "#fca5a5");
        } else {
            setStatus("Botón «" + button.displayNameEs()
                    + "» asignado a «" + action.displayNameEs() + "» (recuerda Guardar cambios).", "#86efac");
        }
        refreshAllVisuals();
    }

    private void executeConflictChoice() {
        if (activeConflict == null) {
            return;
        }
        if (conflictChoiceIndex == 0) {
            BindingConflict resolved = activeConflict;
            workingProfile.resolveConflictBySwapping(resolved);
            activeConflict = null;
            setStatus("⇄ Asignaciones intercambiadas entre «" + resolved.targetAction().displayNameEs()
                    + "» y «" + resolved.conflictingAction().displayNameEs() + "».", "#86efac");
        } else {
            cancelConflict();
            return;
        }
        refreshAllVisuals();
    }

    private void cancelConflict() {
        activeConflict = null;
        setStatus("Cambio descartado; se conservaron las asignaciones anteriores.", "#b8ac99");
        refreshAllVisuals();
    }

    private void restoreDefaults() {
        workingProfile.restoreDefaults();
        activeConflict = null;
        capturingKey = false;
        capturingGamepad = false;
        setStatus("↺ Valores por defecto restaurados (pulsa Guardar cambios para persistirlos).", "#93c5fd");
        refreshAllVisuals();
    }

    private void saveChanges() {
        liveProfile.copyFrom(workingProfile);
        onProfileApplied.accept(liveProfile);
        try {
            store.save(liveProfile);
            setStatus("✓ Controles guardados correctamente en " + store.getConfigFile(), "#86efac");
        } catch (IOException ex) {
            setStatus("Controles aplicados en memoria (no se pudo escribir en disco: " + ex.getMessage() + ")", "#fde047");
        }
        refreshAllVisuals();
    }

    private void setStatus(String message, String hexColor) {
        statusFeedbackLabel.setText(message);
        statusFeedbackLabel.setStyle(
                "-fx-text-fill: " + hexColor + "; -fx-font-family: 'Consolas'; -fx-font-size: 12.5px;");
    }

    private void refreshAllVisuals() {
        for (int i = 0; i < ACTIONS.length; i++) {
            ControlAction action = ACTIONS[i];
            ActionBinding binding = workingProfile.get(action);
            RowWidgets widgets = rowWidgetsMap.get(action);
            boolean rowActive = (focusRow == i) && activeConflict == null;

            widgets.rowBox().setStyle(rowActive
                    ? "-fx-background-color: rgba(45, 36, 26, 0.72); -fx-background-radius: 4;"
                    : "-fx-background-color: rgba(24, 22, 28, 0.45); -fx-background-radius: 4;");

            boolean keyFocused = rowActive && focusCol == 0;
            if (keyFocused && capturingKey) {
                widgets.keyButton().setText("⌨ Pulsa tecla... [Esc]");
                widgets.keyButton().setStyle(captureCellStyle());
            } else {
                widgets.keyButton().setText((keyFocused ? "▸ " : "") + "[ " + binding.formattedKeyEs() + " ]");
                widgets.keyButton().setStyle(bindingCellStyle(keyFocused));
            }
            widgets.keyButton().setEffect(keyFocused ? focusGlow : null);

            boolean padFocused = rowActive && focusCol == 1;
            if (padFocused && capturingGamepad) {
                GamepadButton candidate = GAMEPAD_BUTTONS[pendingGamepadPickerIndex];
                widgets.gamepadButton().setText("◀ " + candidate.displayNameEs() + " ▶");
                widgets.gamepadButton().setStyle(captureCellStyle());
            } else {
                widgets.gamepadButton().setText((padFocused ? "▸ " : "") + "[ " + binding.formattedGamepadEs() + " ]");
                widgets.gamepadButton().setStyle(bindingCellStyle(padFocused));
            }
            widgets.gamepadButton().setEffect(padFocused ? focusGlow : null);
        }

        // Conflict Banner
        boolean hasConflict = activeConflict != null;
        conflictBanner.setManaged(hasConflict);
        conflictBanner.setVisible(hasConflict);
        if (hasConflict) {
            conflictMessageLabel.setText("⚠ " + activeConflict.messageEs());
            boolean swapFocused = conflictChoiceIndex == 0;
            swapConflictBtn.setText((swapFocused ? "▸ " : "") + "Intercambiar asignaciones");
            swapConflictBtn.setStyle(ArpgUiTheme.arpgButtonStyle(swapFocused, true, true));
            swapConflictBtn.setEffect(swapFocused ? focusGlow : null);

            boolean cancelFocused = conflictChoiceIndex == 1;
            cancelConflictBtn.setText((cancelFocused ? "▸ " : "") + "Cancelar");
            cancelConflictBtn.setStyle(ArpgUiTheme.arpgButtonStyle(cancelFocused, true, false));
            cancelConflictBtn.setEffect(cancelFocused ? focusGlow : null);
        }

        // Footer Buttons
        boolean footerActive = (focusRow == FOOTER_ROW_INDEX) && !hasConflict && !capturingKey && !capturingGamepad;
        styleFooterBtn(restoreDefaultsBtn, "Restaurar por defecto [R]", footerActive && focusCol == 0, false);
        styleFooterBtn(saveChangesBtn, "Guardar cambios", footerActive && focusCol == 1, true);
        styleFooterBtn(backBtn, "Volver al menú [Esc]", footerActive && focusCol == 2, false);
    }

    private void styleFooterBtn(Button btn, String text, boolean focused, boolean primary) {
        btn.setText((focused ? "▸ " : "") + text);
        btn.setStyle(ArpgUiTheme.arpgButtonStyle(focused, true, primary));
        btn.setEffect(focused ? focusGlow : null);
    }

    private static String bindingCellStyle(boolean focused) {
        return focused
                ? "-fx-background-color: #3a2b1a; -fx-text-fill: #fde68a; -fx-border-color: #f5b942;"
                + "-fx-border-width: 2; -fx-border-radius: 4; -fx-background-radius: 4;"
                + "-fx-font-family: 'Consolas'; -fx-font-size: 12.5px; -fx-font-weight: bold; -fx-cursor: hand;"
                : "-fx-background-color: #1c1920; -fx-text-fill: #dfd4c1; -fx-border-color: #574938;"
                + "-fx-border-width: 1.2; -fx-border-radius: 4; -fx-background-radius: 4;"
                + "-fx-font-family: 'Consolas'; -fx-font-size: 12px; -fx-cursor: hand;";
    }

    private static String captureCellStyle() {
        return "-fx-background-color: #133836; -fx-text-fill: #5eead4; -fx-border-color: #2dd4bf;"
                + "-fx-border-width: 2.2; -fx-border-radius: 4; -fx-background-radius: 4;"
                + "-fx-font-family: 'Consolas'; -fx-font-size: 12px; -fx-font-weight: bold;";
    }

    private record RowWidgets(HBox rowBox, Button keyButton, Button gamepadButton) {
    }
}
