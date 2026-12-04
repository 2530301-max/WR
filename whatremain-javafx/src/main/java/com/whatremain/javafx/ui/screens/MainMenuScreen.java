package com.whatremain.javafx.ui.screens;

import com.whatremain.javafx.input.binding.GamepadButton;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Screen 1 — Dark-Fantasy ARPG Start Menu ({@code Nueva partida}, {@code Continuar}, {@code Configuración}, {@code Salir}).
 *
 * <p>Operable 100% without a mouse using {@code ↑/↓}, {@code W/S}, {@code Tab}, {@code Enter/Espacio},
 * {@code Esc}, or controller D-Pad + {@code Botón A / B}. Automatically skips {@code Continuar} when disabled.
 */
public final class MainMenuScreen implements NavigableArpgScreen {

    private static final int IDX_NEW_GAME = 0;
    private static final int IDX_CONTINUE = 1;
    private static final int IDX_SETTINGS = 2;
    private static final int IDX_EXIT = 3;

    private final BooleanSupplier canContinueSupplier;
    private final Runnable onNewGame;
    private final Runnable onContinueGame;
    private final Runnable onOpenControls;
    private final Runnable onExitGame;

    private final BorderPane root = new BorderPane();
    private final Label saveStatusBadge = new Label();
    private final Button newGameButton = new Button();
    private final Button continueButton = new Button();
    private final Button settingsButton = new Button();
    private final Button exitButton = new Button();
    private final List<Button> menuButtons;
    private final DropShadow focusGlow = ArpgUiTheme.createFocusGlow();

    private int focusedIndex = IDX_NEW_GAME;
    private boolean canContinue;
    private boolean justFinishedRun;

    public MainMenuScreen(
            BooleanSupplier canContinueSupplier,
            Runnable onNewGame,
            Runnable onContinueGame,
            Runnable onOpenControls,
            Runnable onExitGame) {
        this.canContinueSupplier = Objects.requireNonNull(canContinueSupplier, "canContinueSupplier");
        this.onNewGame = Objects.requireNonNull(onNewGame, "onNewGame");
        this.onContinueGame = Objects.requireNonNull(onContinueGame, "onContinueGame");
        this.onOpenControls = Objects.requireNonNull(onOpenControls, "onOpenControls");
        this.onExitGame = Objects.requireNonNull(onExitGame, "onExitGame");
        this.menuButtons = List.of(newGameButton, continueButton, settingsButton, exitButton);

        buildLayout();
    }

    @Override
    public Region getRoot() {
        return root;
    }

    public void markRunFinished() {
        this.justFinishedRun = true;
    }

    @Override
    public void onShow() {
        this.canContinue = canContinueSupplier.getAsBoolean();
        if (canContinue) {
            this.justFinishedRun = false;
            saveStatusBadge.setText("❖ Partida guardada detectada — Lista para reanudar");
            saveStatusBadge.setStyle(
                    "-fx-text-fill: #86efac; -fx-font-family: 'Consolas'; -fx-font-size: 12px;"
                            + "-fx-background-color: rgba(20, 42, 30, 0.72); -fx-padding: 5 12 5 12;"
                            + "-fx-border-color: #2f6f4e; -fx-border-radius: 3; -fx-background-radius: 3;");
            focusedIndex = IDX_CONTINUE;
        } else if (justFinishedRun) {
            saveStatusBadge.setText("★ Partida finalizada — Inicia una nueva partida");
            saveStatusBadge.setStyle(
                    "-fx-text-fill: #fde68a; -fx-font-family: 'Consolas'; -fx-font-size: 12px;"
                            + "-fx-background-color: rgba(48, 36, 16, 0.80); -fx-padding: 5 12 5 12;"
                            + "-fx-border-color: #b08d57; -fx-border-radius: 3; -fx-background-radius: 3;");
            focusedIndex = IDX_NEW_GAME;
        } else {
            saveStatusBadge.setText("• Sin partida guardada activa — Inicia una nueva expedición");
            saveStatusBadge.setStyle(
                    "-fx-text-fill: #9ca3af; -fx-font-family: 'Consolas'; -fx-font-size: 12px;"
                            + "-fx-background-color: rgba(24, 22, 28, 0.72); -fx-padding: 5 12 5 12;"
                            + "-fx-border-color: #443c35; -fx-border-radius: 3; -fx-background-radius: 3;");
            if (focusedIndex == IDX_CONTINUE) {
                focusedIndex = IDX_NEW_GAME;
            }
        }
        refreshButtonsVisualState();
    }

    @Override
    public boolean handleKeyPressed(KeyEvent event) {
        KeyCode code = event.getCode();
        if (code == KeyCode.UP || code == KeyCode.W) {
            moveFocus(-1);
            return true;
        }
        if (code == KeyCode.DOWN || code == KeyCode.S) {
            moveFocus(1);
            return true;
        }
        if (code == KeyCode.TAB) {
            moveFocus(event.isShiftDown() ? -1 : 1);
            return true;
        }
        if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
            activateFocusedOption();
            return true;
        }
        if (code == KeyCode.ESCAPE) {
            focusedIndex = IDX_EXIT;
            refreshButtonsVisualState();
            return true;
        }
        return false;
    }

    @Override
    public boolean handleGamepadButton(GamepadButton button) {
        return UiNavInput.fromGamepad(button).map(nav -> {
            switch (nav) {
                case UP, PREV_FOCUS -> moveFocus(-1);
                case DOWN, NEXT_FOCUS -> moveFocus(1);
                case CONFIRM -> activateFocusedOption();
                case CANCEL -> {
                    focusedIndex = IDX_EXIT;
                    refreshButtonsVisualState();
                }
                default -> {
                }
            }
            return true;
        }).orElse(false);
    }

    private void buildLayout() {
        root.setStyle(ArpgUiTheme.ROOT_BACKGROUND_STYLE);

        Label crestLabel = new Label("✦  CRÓNICAS DEL VIEJO BASTIÓN  ✦");
        crestLabel.setStyle("-fx-text-fill: #b08d57; -fx-font-family: 'Consolas'; -fx-font-size: 12px;");

        Label emblemTitle = new Label("WHAT REMAIN");
        emblemTitle.setStyle(
                "-fx-text-fill: #f5c976; -fx-font-family: 'Georgia'; -fx-font-size: 50px; -fx-font-weight: bold;");
        emblemTitle.setEffect(ArpgUiTheme.createFocusGlow());

        Label tagline = new Label("RPG de Acción Isométrico en un Mundo de Ceniza y Corrupción Arcana");
        tagline.setStyle(ArpgUiTheme.SUBTITLE_STYLE);

        VBox menuCard = new VBox(12);
        menuCard.setAlignment(Pos.CENTER);
        menuCard.setPadding(new Insets(26, 34, 26, 34));
        menuCard.setMaxWidth(420);
        menuCard.setStyle(ArpgUiTheme.CARD_PANEL_STYLE);

        configureMenuButton(IDX_NEW_GAME, newGameButton, () -> {
            this.justFinishedRun = false;
            onNewGame.run();
        });
        configureMenuButton(IDX_CONTINUE, continueButton, onContinueGame);
        configureMenuButton(IDX_SETTINGS, settingsButton, onOpenControls);
        configureMenuButton(IDX_EXIT, exitButton, onExitGame);

        menuCard.getChildren().addAll(newGameButton, continueButton, settingsButton, exitButton);

        VBox centerColumn = new VBox(16, crestLabel, emblemTitle, tagline, saveStatusBadge, menuCard);
        centerColumn.setAlignment(Pos.CENTER);
        centerColumn.setPadding(new Insets(32));

        root.setCenter(centerColumn);
        root.setBottom(ArpgUiTheme.buildControlHintsFooter(
                "[↑ / ↓  o  W / S] Navegar menú    •    [Enter / Espacio / Botón A] Seleccionar    •    [Mando Cruceta + A] Compatible"));
    }

    private void configureMenuButton(int index, Button button, Runnable action) {
        button.setPrefWidth(340);
        button.setPrefHeight(46);
        button.setFocusTraversable(false);
        button.setOnMouseEntered(e -> {
            if (isOptionEnabled(index)) {
                focusedIndex = index;
                refreshButtonsVisualState();
            }
        });
        button.setOnAction(e -> {
            if (isOptionEnabled(index)) {
                focusedIndex = index;
                refreshButtonsVisualState();
                action.run();
            }
        });
    }

    private void moveFocus(int delta) {
        int count = menuButtons.size();
        int candidate = focusedIndex;
        for (int attempt = 0; attempt < count; attempt++) {
            candidate = (candidate + delta + count) % count;
            if (isOptionEnabled(candidate)) {
                focusedIndex = candidate;
                break;
            }
        }
        refreshButtonsVisualState();
    }

    private void activateFocusedOption() {
        if (!isOptionEnabled(focusedIndex)) {
            return;
        }
        switch (focusedIndex) {
            case IDX_NEW_GAME -> {
                this.justFinishedRun = false;
                onNewGame.run();
            }
            case IDX_CONTINUE -> onContinueGame.run();
            case IDX_SETTINGS -> onOpenControls.run();
            case IDX_EXIT -> onExitGame.run();
            default -> {
            }
        }
    }

    private boolean isOptionEnabled(int index) {
        return index != IDX_CONTINUE || canContinue;
    }

    private void refreshButtonsVisualState() {
        String[] baseLabels = {
                "Nueva partida",
                "Continuar",
                "Configuración",
                "Salir"
        };
        for (int i = 0; i < menuButtons.size(); i++) {
            Button btn = menuButtons.get(i);
            boolean enabled = isOptionEnabled(i);
            boolean focused = (i == focusedIndex) && enabled;
            btn.setDisable(!enabled);
            btn.setText((focused ? "▸  " : "   ") + baseLabels[i]);
            btn.setStyle(ArpgUiTheme.arpgButtonStyle(focused, enabled, i == IDX_NEW_GAME || i == IDX_CONTINUE));
            btn.setEffect(focused ? focusGlow : null);
        }
    }
}
