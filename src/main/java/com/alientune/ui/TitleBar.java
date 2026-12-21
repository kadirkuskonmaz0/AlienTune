package com.alientune.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Custom 36px frameless window title bar.
 * Supports dragging the undecorated Stage, minimizing, and smooth animated close hover.
 */
public class TitleBar extends HBox {
    private double dragOffsetX;
    private double dragOffsetY;

    public TitleBar(Stage stage, Runnable onCloseRequest) {
        getStyleClass().add("title-bar");
        setAlignment(Pos.CENTER_LEFT);
        setPadding(new Insets(0, 0, 0, 14));
        setSpacing(10);

        // Minimal geometric blueprint mark
        Pane mark = createBrandMark();

        Label brandLabel = new Label("ALIEN TUNE");
        brandLabel.getStyleClass().add("title-brand");

        Label stageBadge = new Label("STAGE 01 // UI");
        stageBadge.getStyleClass().add("title-badge");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button minimizeBtn = new Button("—");
        minimizeBtn.getStyleClass().add("window-btn");
        minimizeBtn.setFocusTraversable(false);
        Animations.installAnimatedBgHover(
                minimizeBtn,
                Color.web("#0A0A0A", 0.0),
                Color.web("#1C1C1C", 1.0),
                Duration.millis(140)
        );
        minimizeBtn.setOnAction(e -> stage.setIconified(true));

        Button closeBtn = new Button("✕");
        closeBtn.getStyleClass().addAll("window-btn", "window-btn-close");
        closeBtn.setFocusTraversable(false);
        Animations.installAnimatedBgHover(
                closeBtn,
                Color.web("#0A0A0A", 0.0),
                Theme.CLOSE_HOVER,
                Duration.millis(180)
        );
        closeBtn.setOnAction(e -> onCloseRequest.run());

        getChildren().addAll(mark, brandLabel, stageBadge, spacer, minimizeBtn, closeBtn);

        // Window dragging logic on the title bar area
        setOnMousePressed(e -> {
            dragOffsetX = e.getSceneX();
            dragOffsetY = e.getSceneY();
        });
        setOnMouseDragged(e -> {
            stage.setX(e.getScreenX() - dragOffsetX);
            stage.setY(e.getScreenY() - dragOffsetY);
        });
    }

    private Pane createBrandMark() {
        Pane pane = new Pane();
        pane.setMinSize(16, 16);
        pane.setPrefSize(16, 16);
        pane.setMaxSize(16, 16);

        Rectangle box = new Rectangle(2, 2, 12, 12);
        box.setFill(Color.TRANSPARENT);
        box.setStroke(Theme.PRIMARY);
        box.setStrokeWidth(1.0);

        Line d1 = new Line(2, 2, 14, 14);
        d1.setStroke(Theme.SECONDARY);
        d1.setStrokeWidth(0.9);

        Line d2 = new Line(14, 2, 2, 14);
        d2.setStroke(Theme.SECONDARY);
        d2.setStrokeWidth(0.9);

        Rectangle core = new Rectangle(6.5, 6.5, 3, 3);
        core.setFill(Theme.PRIMARY);

        pane.getChildren().addAll(box, d1, d2, core);
        return pane;
    }
}
