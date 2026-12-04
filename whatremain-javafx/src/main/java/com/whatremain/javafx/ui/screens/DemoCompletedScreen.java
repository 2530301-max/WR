package com.whatremain.javafx.ui.screens;

import com.whatremain.javafx.input.binding.GamepadButton;
import com.whatremain.runtime.CharacterClassId;
import com.whatremain.runtime.HerebosFinalWordsEvent;
import com.whatremain.runtime.snapshot.PlayerHudView;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.Objects;

/**
 * Full-screen dark-fantasy end-of-demo modal window shown after defeating Herebos Fiel.
 * Displays the demo completion notice and returns the player cleanly to the Start Menu.
 */
public final class DemoCompletedScreen implements NavigableArpgScreen {

    private final Runnable onReturnToMainMenu;

    private final BorderPane root = new BorderPane();
    private final Label summaryBadge = new Label();
    private final Label prophecyTextLabel = new Label();
    private final Button returnToMenuButton = new Button("Volver al menú principal");

    public DemoCompletedScreen(Runnable onReturnToMainMenu) {
        this.onReturnToMainMenu = Objects.requireNonNull(onReturnToMainMenu, "onReturnToMainMenu");
        buildLayout();
    }

    public void showVictory(
            CharacterClassId classId,
            HerebosFinalWordsEvent finalWords,
            PlayerHudView hud) {
        HerebosFinalWordsEvent resolvedWords = finalWords != null
                ? finalWords
                : HerebosFinalWordsEvent.forClass(classId != null ? classId : CharacterClassId.PALADIN);

        if (hud != null) {
            summaryBadge.setText("Clase: " + hud.className()
                    + "   •   Nivel " + hud.level()
                    + "   •   XP " + hud.xp()
                    + "   •   Jefe derrotado: Herebos Fiel");
        } else {
            summaryBadge.setText("Jefe derrotado: Herebos Fiel, Vasallo de Malakor");
        }
        prophecyTextLabel.setText("«" + resolvedWords.laughAndWarningEs() + "»");
    }

    @Override
    public Region getRoot() {
        return root;
    }

    @Override
    public void onShow() {
        returnToMenuButton.setStyle(ArpgUiTheme.arpgButtonStyle(true, true, true));
        returnToMenuButton.setEffect(ArpgUiTheme.createFocusGlow());
    }

    @Override
    public boolean handleKeyPressed(KeyEvent event) {
        KeyCode code = event.getCode();
        if (code == KeyCode.ENTER || code == KeyCode.SPACE || code == KeyCode.ESCAPE) {
            onReturnToMainMenu.run();
            return true;
        }
        return false;
    }

    @Override
    public boolean handleGamepadButton(GamepadButton button) {
        return UiNavInput.fromGamepad(button).map(nav -> {
            if (nav == UiNavInput.CONFIRM || nav == UiNavInput.CANCEL) {
                onReturnToMainMenu.run();
                return true;
            }
            return false;
        }).orElse(false);
    }

    private void buildLayout() {
        root.setStyle(ArpgUiTheme.ROOT_BACKGROUND_STYLE);

        Label emblemLabel = new Label("★  GAME OVER — FIN DE LA DEMO  ★");
        emblemLabel.setStyle("-fx-text-fill: #facc15; -fx-font-family: 'Consolas'; -fx-font-size: 14px; -fx-font-weight: bold;");

        Label titleLabel = new Label("GAME OVER");
        titleLabel.setStyle(
                "-fx-text-fill: #fde68a; -fx-font-family: 'Georgia'; -fx-font-size: 44px; -fx-font-weight: bold;");
        titleLabel.setEffect(ArpgUiTheme.createFocusGlow());

        Label noticeBody = new Label(
                "Has derrotado a Herebos Fiel y cruzado la salida del salón.\n"
                        + "La demo de WhatRemain ha terminado. Pulsa continuar para volver al menú principal.");
        noticeBody.setWrapText(true);
        noticeBody.setAlignment(Pos.CENTER);
        noticeBody.setMaxWidth(640);
        noticeBody.setStyle(ArpgUiTheme.BODY_TEXT_STYLE + "-fx-text-alignment: center;");

        summaryBadge.setStyle(
                "-fx-text-fill: #86efac; -fx-font-family: 'Consolas'; -fx-font-size: 12.5px;"
                        + "-fx-background-color: rgba(20, 42, 30, 0.72); -fx-padding: 6 14 6 14;"
                        + "-fx-border-color: #2f6f4e; -fx-border-radius: 3; -fx-background-radius: 3;");

        Label prophecyHeader = new Label("☠ ÚLTIMAS PALABRAS DE HEREBOS FIEL");
        prophecyHeader.setStyle(
                "-fx-text-fill: #fda4af; -fx-font-family: 'Consolas'; -fx-font-size: 12px; -fx-font-weight: bold;");

        prophecyTextLabel.setWrapText(true);
        prophecyTextLabel.setMaxWidth(580);
        prophecyTextLabel.setStyle(
                "-fx-text-fill: #fef2f2; -fx-font-family: 'Georgia'; -fx-font-size: 14.5px; -fx-font-style: italic;");

        VBox prophecyCard = new VBox(8, prophecyHeader, prophecyTextLabel);
        prophecyCard.setAlignment(Pos.CENTER_LEFT);
        prophecyCard.setPadding(new Insets(14, 18, 14, 18));
        prophecyCard.setMaxWidth(640);
        prophecyCard.setStyle(
                "-fx-background-color: rgba(38, 12, 16, 0.90);"
                        + "-fx-border-color: #f43f5e;"
                        + "-fx-border-width: 1.5;"
                        + "-fx-border-radius: 5;"
                        + "-fx-background-radius: 5;");

        returnToMenuButton.setPrefWidth(320);
        returnToMenuButton.setPrefHeight(48);
        returnToMenuButton.setFocusTraversable(false);
        returnToMenuButton.setStyle(ArpgUiTheme.arpgButtonStyle(true, true, true));
        returnToMenuButton.setEffect(ArpgUiTheme.createFocusGlow());
        returnToMenuButton.setOnAction(e -> onReturnToMainMenu.run());

        VBox modalCard = new VBox(18, emblemLabel, titleLabel, noticeBody, summaryBadge, prophecyCard, returnToMenuButton);
        modalCard.setAlignment(Pos.CENTER);
        modalCard.setPadding(new Insets(32, 42, 32, 42));
        modalCard.setMaxWidth(720);
        modalCard.setStyle(ArpgUiTheme.FOCUSED_CARD_PANEL_STYLE);

        VBox centerWrapper = new VBox(modalCard);
        centerWrapper.setAlignment(Pos.CENTER);
        centerWrapper.setPadding(new Insets(32));

        root.setCenter(centerWrapper);
        root.setBottom(ArpgUiTheme.buildControlHintsFooter(
                "[Enter / Espacio / Esc / Botón A] Volver al menú principal"));
    }
}
