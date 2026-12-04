package com.whatremain.javafx.ui.screens;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.paint.Color;

/**
 * Centralized dark-fantasy ARPG visual tokens, typography, focus highlights, and reusable UI builders.
 * Editing constants in this class updates the look-and-feel across Main Menu, Controls Config, and Class Selection.
 */
public final class ArpgUiTheme {

    public static final String ROOT_BACKGROUND_STYLE =
            "-fx-background-color: radial-gradient(center 50% 38%, radius 75%, #1d1624, #0a0b0f);";

    public static final String CARD_PANEL_STYLE =
            "-fx-background-color: rgba(18, 16, 21, 0.93);"
                    + "-fx-border-color: #6b583f;"
                    + "-fx-border-width: 1.5;"
                    + "-fx-border-radius: 5;"
                    + "-fx-background-radius: 5;";

    public static final String FOCUSED_CARD_PANEL_STYLE =
            "-fx-background-color: rgba(34, 27, 22, 0.97);"
                    + "-fx-border-color: #f5b942;"
                    + "-fx-border-width: 2.2;"
                    + "-fx-border-radius: 5;"
                    + "-fx-background-radius: 5;";

    public static final String TITLE_STYLE =
            "-fx-text-fill: #f3c878; -fx-font-family: 'Georgia'; -fx-font-size: 32px; -fx-font-weight: bold;";

    public static final String SUBTITLE_STYLE =
            "-fx-text-fill: #b8ac99; -fx-font-family: 'Consolas'; -fx-font-size: 13px;";

    public static final String SECTION_HEADER_STYLE =
            "-fx-text-fill: #e8c27a; -fx-font-family: 'Georgia'; -fx-font-size: 16px; -fx-font-weight: bold;";

    public static final String BODY_TEXT_STYLE =
            "-fx-text-fill: #e6dccb; -fx-font-family: 'Georgia'; -fx-font-size: 13.5px;";

    public static final String MONO_MUTED_STYLE =
            "-fx-text-fill: #9ca3af; -fx-font-family: 'Consolas'; -fx-font-size: 12px;";

    private ArpgUiTheme() {
    }

    public static String arpgButtonStyle(boolean focused, boolean enabled, boolean primaryAccent) {
        if (!enabled) {
            return "-fx-background-color: rgba(20, 19, 22, 0.65);"
                    + "-fx-text-fill: #57534e;"
                    + "-fx-border-color: #2f2b28;"
                    + "-fx-border-width: 1.2;"
                    + "-fx-border-radius: 4;"
                    + "-fx-background-radius: 4;"
                    + "-fx-font-family: 'Georgia'; -fx-font-size: 15px;";
        }
        if (focused) {
            String bg = primaryAccent ? "#3d2b16" : "#2f251c";
            return "-fx-background-color: " + bg + ";"
                    + "-fx-text-fill: #fde68a;"
                    + "-fx-border-color: #f5b942;"
                    + "-fx-border-width: 2.2;"
                    + "-fx-border-radius: 4;"
                    + "-fx-background-radius: 4;"
                    + "-fx-font-family: 'Georgia'; -fx-font-size: 15px; -fx-font-weight: bold;"
                    + "-fx-cursor: hand;";
        }
        String bg = primaryAccent ? "#251d17" : "#1a171c";
        String border = primaryAccent ? "#9a7b4f" : "#6b583f";
        return "-fx-background-color: " + bg + ";"
                + "-fx-text-fill: #e7dcc9;"
                + "-fx-border-color: " + border + ";"
                + "-fx-border-width: 1.4;"
                + "-fx-border-radius: 4;"
                + "-fx-background-radius: 4;"
                + "-fx-font-family: 'Georgia'; -fx-font-size: 15px;"
                + "-fx-cursor: hand;";
    }

    public static DropShadow createFocusGlow() {
        DropShadow glow = new DropShadow();
        glow.setColor(Color.web("#f5b942", 0.52));
        glow.setRadius(14.0);
        glow.setSpread(0.18);
        return glow;
    }

    public static HBox buildControlHintsFooter(String hintsTextEs) {
        Label label = new Label(hintsTextEs);
        label.setStyle("-fx-text-fill: #d6c7ae; -fx-font-family: 'Consolas'; -fx-font-size: 12px;");
        label.setWrapText(true);

        HBox bar = new HBox(label);
        bar.setAlignment(Pos.CENTER);
        bar.setPadding(new Insets(9, 16, 9, 16));
        bar.setStyle("-fx-background-color: rgba(12, 11, 15, 0.92);"
                + "-fx-border-color: #4b3f30; -fx-border-width: 1 0 0 0;");
        return bar;
    }

    public static HBox buildComparableStatRow(
            String labelEs, ProgressBar bar, Label numericValueLabel, String accentHex) {
        Label name = new Label(labelEs);
        name.setPrefWidth(108);
        name.setStyle("-fx-text-fill: #dfd4c1; -fx-font-family: 'Consolas'; -fx-font-size: 12px;");

        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setPrefHeight(11);
        bar.setStyle("-fx-accent: " + accentHex + "; -fx-control-inner-background: #17161b;");
        HBox.setHgrow(bar, Priority.ALWAYS);

        numericValueLabel.setPrefWidth(36);
        numericValueLabel.setAlignment(Pos.CENTER_RIGHT);
        numericValueLabel.setStyle(
                "-fx-text-fill: #f3ead8; -fx-font-family: 'Consolas'; -fx-font-size: 12px; -fx-font-weight: bold;");

        HBox row = new HBox(8, name, bar, numericValueLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }
}
