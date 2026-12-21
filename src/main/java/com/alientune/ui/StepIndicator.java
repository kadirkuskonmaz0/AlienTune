package com.alientune.ui;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Line;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * Clean, animated 5-step wizard indicator with progressive connector line.
 */
public class StepIndicator extends VBox {
    private static final String[] STEP_TITLES = {
            "KİMLİK & GÖVDE",
            "GEOMETRİ",
            "CoG BLUEPRINT",
            "GÜÇ & İTKİ",
            "KONTROLCÜ & MOD"
    };

    private final List<StackPane> nodes = new ArrayList<>();
    private final List<Label> nodeTexts = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private final Line activeProgressLine;
    private final Pane progressTrackPane;
    private int currentStep = 0;

    public StepIndicator() {
        getStyleClass().add("wizard-header");
        setPadding(new Insets(14, 28, 12, 28));
        setSpacing(10);

        HBox row = new HBox();
        row.setAlignment(Pos.CENTER);

        for (int i = 0; i < STEP_TITLES.length; i++) {
            StackPane circle = new StackPane();
            circle.getStyleClass().add("step-node");
            Label num = new Label("0" + (i + 1));
            num.getStyleClass().add("step-node-text");
            circle.getChildren().add(num);

            Label text = new Label(STEP_TITLES[i]);
            text.getStyleClass().add("step-label");

            VBox stepCol = new VBox(6, circle, text);
            stepCol.setAlignment(Pos.CENTER);
            stepCol.setMinWidth(104);

            nodes.add(circle);
            nodeTexts.add(num);
            labels.add(text);
            row.getChildren().add(stepCol);

            if (i < STEP_TITLES.length - 1) {
                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                row.getChildren().add(spacer);
            }
        }

        // Thin animated progress bar underneath
        progressTrackPane = new Pane();
        progressTrackPane.setPrefHeight(2);
        progressTrackPane.setMinHeight(2);
        progressTrackPane.setMaxHeight(2);

        Line bgLine = new Line(0, 1, 100, 1);
        bgLine.setStroke(Theme.BORDER);
        bgLine.setStrokeWidth(1.5);
        bgLine.endXProperty().bind(progressTrackPane.widthProperty());

        activeProgressLine = new Line(0, 1, 0, 1);
        activeProgressLine.setStroke(Theme.PRIMARY);
        activeProgressLine.setStrokeWidth(1.5);

        progressTrackPane.getChildren().addAll(bgLine, activeProgressLine);
        progressTrackPane.widthProperty().addListener((obs, o, n) -> updateProgressLine(currentStep, false));

        getChildren().addAll(row, progressTrackPane);
        setStep(0);
    }

    public void setStep(int stepIndex) {
        this.currentStep = Math.max(0, Math.min(STEP_TITLES.length - 1, stepIndex));

        for (int i = 0; i < nodes.size(); i++) {
            StackPane circle = nodes.get(i);
            Label num = nodeTexts.get(i);
            Label label = labels.get(i);

            circle.getStyleClass().removeAll("step-node-active", "step-node-done");
            num.getStyleClass().removeAll("step-node-text-active", "step-node-text-done");
            label.getStyleClass().removeAll("step-label-active", "step-label-done");

            if (i == currentStep) {
                circle.getStyleClass().add("step-node-active");
                num.getStyleClass().add("step-node-text-active");
                label.getStyleClass().add("step-label-active");
                num.setText("0" + (i + 1));

                ScaleTransition pulse = new ScaleTransition(Duration.millis(220), circle);
                pulse.setFromX(0.84);
                pulse.setFromY(0.84);
                pulse.setToX(1.0);
                pulse.setToY(1.0);
                pulse.setInterpolator(Animations.EASE_OUT);
                pulse.play();
            } else if (i < currentStep) {
                circle.getStyleClass().add("step-node-done");
                num.getStyleClass().add("step-node-text-done");
                label.getStyleClass().add("step-label-done");
                num.setText("✓");
            } else {
                num.setText("0" + (i + 1));
            }
        }

        updateProgressLine(currentStep, true);
    }

    private void updateProgressLine(int stepIndex, boolean animate) {
        double width = progressTrackPane.getWidth();
        if (width <= 0) return;

        double targetX = width * ((stepIndex + 0.5) / STEP_TITLES.length);
        if (!animate) {
            activeProgressLine.setEndX(targetX);
            return;
        }
        Timeline tl = new Timeline(new KeyFrame(
                Duration.millis(320),
                new KeyValue(activeProgressLine.endXProperty(), targetX, Animations.EASE_OUT)
        ));
        tl.play();
    }
}
