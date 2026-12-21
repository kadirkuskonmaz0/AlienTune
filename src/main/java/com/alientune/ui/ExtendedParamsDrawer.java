package com.alientune.ui;

import com.alientune.model.PhysicsParameter;
import com.alientune.model.PhysicsParameter.Source;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Animated right-side slide-in drawer displaying categorized, traceable PhysicsParameters.
 * Users can override any parameter (badge turns [MANUEL]), save & recalculate PIDs,
 * or reset all overrides back to theoretical / Blackbox System ID defaults.
 */
public class ExtendedParamsDrawer extends StackPane {

    private static class RowHandle {
        final PhysicsParameter param;
        final TextField field;
        final Label badge;
        final HBox box;
        boolean dirty = false;

        RowHandle(PhysicsParameter param, TextField field, Label badge, HBox box) {
            this.param = param;
            this.field = field;
            this.badge = badge;
            this.box = box;
        }
    }

    private final List<RowHandle> rows = new ArrayList<>();
    private final Label errorBanner;
    private final BorderPane drawer;

    public ExtendedParamsDrawer(List<PhysicsParameter> params,
                                Consumer<Map<String, Double>> onSaveAndRecalculate,
                                Runnable onResetDefaults,
                                Runnable onClose) {
        getStyleClass().add("modal-backdrop");
        setAlignment(Pos.CENTER_RIGHT);

        drawer = new BorderPane();
        drawer.getStyleClass().add("params-drawer");
        drawer.setMinWidth(430);
        drawer.setPrefWidth(450);
        drawer.setMaxWidth(470);

        // Header
        HBox header = new HBox(10);
        header.getStyleClass().add("drawer-header");
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(16, 20, 14, 20));

        VBox titleBlock = new VBox(2);
        Label kicker = new Label("AŞAMA 5.1 // FİZİK & MODEL VERİLERİ");
        kicker.getStyleClass().add("page-kicker");
        Label title = new Label("Gelişmiş Parametreler");
        title.getStyleClass().add("page-title");
        title.setStyle("-fx-font-size: 16px;");
        titleBlock.getChildren().addAll(kicker, title);

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button closeBtn = new Button("✕");
        closeBtn.getStyleClass().add("window-btn");
        closeBtn.setMinWidth(32);
        closeBtn.setPrefWidth(32);
        closeBtn.setMinHeight(32);
        closeBtn.setPrefHeight(32);
        closeBtn.setFocusTraversable(false);
        closeBtn.setOnAction(e -> closeAnimated(onClose));
        header.getChildren().addAll(titleBlock, sp, closeBtn);
        drawer.setTop(header);

        // Categorized scrollable body
        VBox body = new VBox(14);
        body.setPadding(new Insets(14, 18, 16, 18));

        errorBanner = new Label();
        errorBanner.getStyleClass().add("error-hint");
        errorBanner.setWrapText(true);
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
        body.getChildren().add(errorBanner);

        Map<String, List<PhysicsParameter>> grouped = new LinkedHashMap<>();
        for (PhysicsParameter p : params) {
            grouped.computeIfAbsent(p.getCategory(), k -> new ArrayList<>()).add(p);
        }

        for (Map.Entry<String, List<PhysicsParameter>> entry : grouped.entrySet()) {
            VBox catCard = new VBox(8);
            catCard.getStyleClass().add("panel");
            catCard.setPadding(new Insets(12, 14, 12, 14));

            Label catTitle = new Label(entry.getKey().toUpperCase());
            catTitle.getStyleClass().add("field-label");
            catCard.getChildren().add(catTitle);

            for (PhysicsParameter p : entry.getValue()) {
                catCard.getChildren().add(createParamRow(p));
            }
            body.getChildren().add(catCard);
        }

        ScrollPane scroll = new ScrollPane(body);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        drawer.setCenter(scroll);

        // Footer buttons
        HBox footer = new HBox(10);
        footer.getStyleClass().add("wizard-footer");
        footer.setPadding(new Insets(12, 18, 12, 18));
        footer.setAlignment(Pos.CENTER_LEFT);

        Button resetBtn = new Button("Varsayılanlara Sıfırla");
        resetBtn.getStyleClass().add("btn-secondary");
        resetBtn.setFocusTraversable(false);
        resetBtn.setOnAction(e -> closeAnimated(onResetDefaults));

        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);

        Button saveBtn = new Button("Kaydet ve Yeniden Hesapla");
        saveBtn.getStyleClass().add("btn-primary");
        saveBtn.setFocusTraversable(false);
        saveBtn.setOnAction(e -> {
            Map<String, Double> overrides = collectAndValidate();
            if (overrides != null) {
                closeAnimated(() -> onSaveAndRecalculate.accept(overrides));
            }
        });

        footer.getChildren().addAll(resetBtn, sp2, saveBtn);
        drawer.setBottom(footer);

        getChildren().add(drawer);

        setOnMouseClicked(e -> {
            if (e.getTarget() == this) {
                closeAnimated(onClose);
            }
        });

        playOpenAnimation();
    }

    private HBox createParamRow(PhysicsParameter p) {
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);

        VBox labelCol = new VBox(2);
        Label nameLbl = new Label(p.getLabel());
        nameLbl.setStyle("-fx-text-fill: #E4E4E4; -fx-font-size: 11px;");
        Label badge = createSourceBadge(p.getSource());
        labelCol.getChildren().addAll(nameLbl, badge);
        HBox.setHgrow(labelCol, Priority.ALWAYS);

        HBox inputBox = new HBox();
        inputBox.getStyleClass().add("input-box");
        inputBox.setAlignment(Pos.CENTER_LEFT);
        inputBox.setMinWidth(138);
        inputBox.setPrefWidth(148);
        inputBox.setMaxWidth(155);

        TextField tf = new TextField(p.formatValue());
        tf.setStyle("-fx-font-size: 11.5px; -fx-padding: 5 6 5 8;");
        HBox.setHgrow(tf, Priority.ALWAYS);

        Label unitLbl = new Label(p.getUnit());
        unitLbl.getStyleClass().add("unit-tag");
        unitLbl.setStyle("-fx-font-size: 9.5px; -fx-padding: 0 6 0 4;");

        inputBox.getChildren().addAll(tf, unitLbl);

        RowHandle handle = new RowHandle(p, tf, badge, inputBox);
        rows.add(handle);

        tf.textProperty().addListener((obs, o, n) -> {
            handle.dirty = true;
            inputBox.getStyleClass().remove("input-error");
            errorBanner.setVisible(false);
            errorBanner.setManaged(false);
            updateBadgeStyle(badge, Source.OVERRIDE);
        });

        row.getChildren().addAll(labelCol, inputBox);
        return row;
    }

    private Map<String, Double> collectAndValidate() {
        Map<String, Double> result = new LinkedHashMap<>();
        List<String> invalidNames = new ArrayList<>();

        for (RowHandle row : rows) {
            row.box.getStyleClass().remove("input-error");
            String raw = row.field.getText() == null ? "" : row.field.getText().trim().replace(',', '.');
            double val;
            try {
                val = Double.parseDouble(raw);
            } catch (NumberFormatException ex) {
                row.box.getStyleClass().add("input-error");
                invalidNames.add(row.param.getLabel());
                continue;
            }
            if (!Double.isFinite(val) || val < row.param.getMinValid() || val > row.param.getMaxValid()) {
                row.box.getStyleClass().add("input-error");
                invalidNames.add(String.format("%s (%.4g – %.4g %s)",
                        row.param.getLabel(), row.param.getMinValid(), row.param.getMaxValid(), row.param.getUnit()));
                continue;
            }
            // Keep existing OVERRIDE or any newly edited field
            if (row.dirty || row.param.getSource() == Source.OVERRIDE) {
                result.put(row.param.getKey(), val);
            }
        }

        if (!invalidNames.isEmpty()) {
            errorBanner.setText("Geçersiz değer: " + String.join(", ", invalidNames));
            errorBanner.setVisible(true);
            errorBanner.setManaged(true);
            return null;
        }
        return result;
    }

    private Label createSourceBadge(Source source) {
        Label badge = new Label();
        updateBadgeStyle(badge, source);
        return badge;
    }

    private void updateBadgeStyle(Label badge, Source source) {
        badge.setText(source.getBadge());
        badge.getStyleClass().removeAll("src-badge-user", "src-badge-theo", "src-badge-bb", "src-badge-override");
        switch (source) {
            case USER_INPUT -> badge.getStyleClass().add("src-badge-user");
            case THEORETICAL -> badge.getStyleClass().add("src-badge-theo");
            case BLACKBOX_SYSTEM_ID -> badge.getStyleClass().add("src-badge-bb");
            case OVERRIDE -> badge.getStyleClass().add("src-badge-override");
        }
    }

    private void playOpenAnimation() {
        setOpacity(0.0);
        drawer.setTranslateX(60);

        FadeTransition fade = new FadeTransition(Duration.millis(200), this);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.setInterpolator(Animations.EASE_OUT);

        TranslateTransition slide = new TranslateTransition(Duration.millis(260), drawer);
        slide.setFromX(60);
        slide.setToX(0);
        slide.setInterpolator(Animations.EASE_OUT);

        new ParallelTransition(fade, slide).play();
    }

    private void closeAnimated(Runnable afterClose) {
        FadeTransition fade = new FadeTransition(Duration.millis(170), this);
        fade.setToValue(0.0);
        TranslateTransition slide = new TranslateTransition(Duration.millis(190), drawer);
        slide.setToX(60);
        ParallelTransition pt = new ParallelTransition(fade, slide);
        pt.setOnFinished(e -> {
            if (afterClose != null) afterClose.run();
        });
        pt.play();
    }
}
