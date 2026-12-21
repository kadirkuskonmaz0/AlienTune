package com.alientune.ui.steps;

import com.alientune.engine.CogCalculator;
import com.alientune.engine.CogCalculator.BalanceStatus;
import com.alientune.engine.CogCalculator.CogResult;
import com.alientune.model.DroneProfile;
import com.alientune.ui.BlueprintCogCanvas;
import com.alientune.ui.SideProfileCogCanvas;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Step 3: Interactive 2D/3D (Y-axis & Z-axis) CoG Assistant.
 * Renders both Top-Down BlueprintCogCanvas and Side-Profile SideProfileCogCanvas
 * with live sliders for Battery Y, Battery Z (-45..+45 mm), and Camera Z (0..+45 mm).
 */
public class CogBlueprintStep extends VBox {
    private final DroneProfile draft;
    private final BlueprintCogCanvas cogCanvas;
    private final SideProfileCogCanvas sideCanvas;
    private final TextField batteryWeightField;
    private final Slider batteryOffsetSlider;
    private final Label sliderValueLabel;
    private final Slider batteryZSlider;
    private final Label batteryZValLabel;
    private final VBox camZGroup;
    private final Slider camZSlider;
    private final Label camZValLabel;
    private final Label offsetReadoutLabel;
    private final Label statusBadgeLabel;
    private final Label recommendationLabel;
    private final Label verticalNoteLabel;
    private final Label massBreakdownLabel;

    private boolean updatingInternally = false;
    private CogResult lastResult;

    public CogBlueprintStep(DroneProfile draft) {
        this.draft = draft;
        setPadding(new Insets(16, 32, 12, 32));
        setSpacing(10);

        VBox header = new VBox(2);
        Label kicker = new Label("ADIM 03 / 05 // CoG ASİSTANI (Y + Z EKSENİ)");
        kicker.getStyleClass().add("page-kicker");
        Label title = new Label("Ağırlık Merkezi (CoG) & Yandan Görünüm");
        title.getStyleClass().add("page-title");
        header.getChildren().addAll(kicker, title);

        HBox split = new HBox(14);
        VBox.setVgrow(split, Priority.ALWAYS);

        // Left: Top-Down Blueprint + Side Profile Blueprint stacked cleanly
        VBox canvasCol = new VBox(8);
        HBox.setHgrow(canvasCol, Priority.ALWAYS);

        VBox topBox = new VBox();
        topBox.getStyleClass().add("blueprint-frame");
        topBox.setAlignment(Pos.CENTER);
        topBox.setPadding(new Insets(3));
        VBox.setVgrow(topBox, Priority.ALWAYS);
        cogCanvas = new BlueprintCogCanvas(520, 268);
        topBox.getChildren().add(cogCanvas);

        VBox sideBox = new VBox();
        sideBox.getStyleClass().add("blueprint-frame");
        sideBox.setAlignment(Pos.CENTER);
        sideBox.setPadding(new Insets(3));
        sideCanvas = new SideProfileCogCanvas(520, 128);
        sideBox.getChildren().add(sideCanvas);

        canvasCol.getChildren().addAll(topBox, sideBox);

        // Right Control & Telemetry Panel
        VBox controlPanel = new VBox(10);
        controlPanel.setMinWidth(280);
        controlPanel.setPrefWidth(292);
        controlPanel.setMaxWidth(302);

        VBox controlsCard = new VBox(9);
        controlsCard.getStyleClass().add("panel");
        controlsCard.setPadding(new Insets(13));

        Label controlsTitle = new Label("KÜTLE & KONUM (Y / Z)");
        controlsTitle.getStyleClass().add("field-label");

        // Battery Weight
        VBox batWeightGroup = new VBox(3);
        Label batWeightLbl = new Label("BATARYA AĞIRLIĞI (g)");
        batWeightLbl.getStyleClass().add("field-label");
        batWeightLbl.setStyle("-fx-font-size: 9px;");
        HBox batWeightBox = new HBox();
        batWeightBox.getStyleClass().add("input-box");
        batWeightBox.setAlignment(Pos.CENTER_LEFT);
        batteryWeightField = new TextField();
        batteryWeightField.setStyle("-fx-padding: 5 8 5 8; -fx-font-size: 12px;");
        HBox.setHgrow(batteryWeightField, Priority.ALWAYS);
        batteryWeightField.textProperty().addListener((obs, o, n) -> {
            if (updatingInternally) return;
            double parsed = parsePositiveDouble(n);
            if (!Double.isNaN(parsed)) {
                batWeightBox.getStyleClass().remove("input-error");
                draft.setBatteryWeightGrams(parsed);
                recalculateAndRedraw();
            } else if (!batWeightBox.getStyleClass().contains("input-error")) {
                batWeightBox.getStyleClass().add("input-error");
            }
        });
        Label gTag = new Label("g");
        gTag.getStyleClass().add("unit-tag");
        batWeightBox.getChildren().addAll(batteryWeightField, gTag);
        batWeightGroup.getChildren().addAll(batWeightLbl, batWeightBox);

        // Battery Y Slider (-40..+40 mm)
        sliderValueLabel = new Label("0.0 mm");
        batteryOffsetSlider = new Slider(-40.0, 40.0, 0.0);
        VBox batYGroup = createSliderBlock("Batarya Ön / Arka (Y mm)", batteryOffsetSlider, sliderValueLabel, val -> {
            draft.setBatteryOffsetYMm(val);
            recalculateAndRedraw();
        });

        // Battery Z Slider (-45..+45 mm)
        batteryZValLabel = new Label("+20.0 mm");
        batteryZSlider = new Slider(-45.0, 45.0, 20.0);
        VBox batZGroup = createSliderBlock("Batarya Dikey Mesafesi (Z mm)", batteryZSlider, batteryZValLabel, val -> {
            draft.setBatteryOffsetZMm(val);
            recalculateAndRedraw();
        });

        // Camera Z Slider (0..+45 mm)
        camZValLabel = new Label("+25.0 mm");
        camZSlider = new Slider(0.0, 45.0, 25.0);
        camZGroup = createSliderBlock("Kamera Dikey Mesafesi (Z mm)", camZSlider, camZValLabel, val -> {
            draft.setCamOffsetZMm(val);
            recalculateAndRedraw();
        });

        // Quick actions
        HBox quickRow = new HBox(6);
        Button autoBalanceBtn = new Button("Otomatik Dengele");
        autoBalanceBtn.getStyleClass().add("btn-primary");
        autoBalanceBtn.setStyle("-fx-font-size: 10.5px; -fx-padding: 5 10 5 10;");
        autoBalanceBtn.setMaxWidth(Double.MAX_VALUE);
        autoBalanceBtn.setFocusTraversable(false);
        HBox.setHgrow(autoBalanceBtn, Priority.ALWAYS);
        autoBalanceBtn.setOnAction(e -> {
            if (lastResult == null) return;
            double clamped = Math.max(-40.0, Math.min(40.0,
                    Math.round(lastResult.idealBatteryOffsetYMm() * 2.0) / 2.0));
            updatingInternally = true;
            draft.setBatteryOffsetYMm(clamped);
            batteryOffsetSlider.setValue(clamped);
            sliderValueLabel.setText(formatSignedMm(clamped));
            updatingInternally = false;
            recalculateAndRedraw();
        });

        Button resetBtn = new Button("0 mm");
        resetBtn.getStyleClass().add("btn-secondary");
        resetBtn.setStyle("-fx-font-size: 10.5px; -fx-padding: 5 10 5 10;");
        resetBtn.setFocusTraversable(false);
        resetBtn.setOnAction(e -> {
            updatingInternally = true;
            draft.setBatteryOffsetYMm(0.0);
            batteryOffsetSlider.setValue(0.0);
            sliderValueLabel.setText("0.0 mm");
            updatingInternally = false;
            recalculateAndRedraw();
        });
        quickRow.getChildren().addAll(autoBalanceBtn, resetBtn);

        controlsCard.getChildren().addAll(controlsTitle, batWeightGroup, batYGroup, batZGroup, camZGroup, quickRow);

        // Telemetry Card
        VBox telemetryCard = new VBox(6);
        telemetryCard.getStyleClass().add("panel");
        telemetryCard.setPadding(new Insets(12));

        HBox teleHeader = new HBox(6);
        teleHeader.setAlignment(Pos.CENTER_LEFT);
        Label teleTitle = new Label("CANLI TELEMETRİ");
        teleTitle.getStyleClass().add("field-label");
        teleTitle.setStyle("-fx-font-size: 9px;");
        Region sp3 = new Region();
        HBox.setHgrow(sp3, Priority.ALWAYS);
        statusBadgeLabel = new Label("İDEAL DENGE");
        statusBadgeLabel.getStyleClass().add("status-badge-ideal");
        teleHeader.getChildren().addAll(teleTitle, sp3, statusBadgeLabel);

        offsetReadoutLabel = new Label("0.0 mm Merkezde");
        offsetReadoutLabel.getStyleClass().add("mono-value");
        offsetReadoutLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: 700;");

        recommendationLabel = new Label();
        recommendationLabel.getStyleClass().add("page-subtitle");
        recommendationLabel.setStyle("-fx-text-fill: #D8D8D8; -fx-font-size: 10.5px;");
        recommendationLabel.setWrapText(true);

        verticalNoteLabel = new Label();
        verticalNoteLabel.getStyleClass().add("mono-muted");
        verticalNoteLabel.setStyle("-fx-text-fill: #B8B8B8; -fx-font-size: 9.5px;");
        verticalNoteLabel.setWrapText(true);

        massBreakdownLabel = new Label();
        massBreakdownLabel.getStyleClass().add("mono-muted");
        massBreakdownLabel.setStyle("-fx-font-size: 9px;");
        massBreakdownLabel.setWrapText(true);

        telemetryCard.getChildren().addAll(teleHeader, offsetReadoutLabel, recommendationLabel, verticalNoteLabel, massBreakdownLabel);

        controlPanel.getChildren().addAll(controlsCard, telemetryCard);
        split.getChildren().addAll(canvasCol, controlPanel);
        getChildren().addAll(header, split);

        syncFromDraft();
    }

    private VBox createSliderBlock(String titleText, Slider slider, Label valLabel,
                                   java.util.function.DoubleConsumer onChanged) {
        VBox group = new VBox(2);
        HBox head = new HBox(6);
        head.setAlignment(Pos.CENTER_LEFT);
        Label lbl = new Label(titleText);
        lbl.getStyleClass().add("field-label");
        lbl.setStyle("-fx-font-size: 9px;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        valLabel.getStyleClass().add("mono-value");
        valLabel.setStyle("-fx-font-size: 10px;");
        head.getChildren().addAll(lbl, sp, valLabel);

        slider.setBlockIncrement(1.0);
        slider.valueProperty().addListener((obs, o, n) -> {
            if (updatingInternally) return;
            double rounded = Math.round(n.doubleValue() * 2.0) / 2.0;
            valLabel.setText(formatSignedMm(rounded));
            onChanged.accept(rounded);
        });
        group.getChildren().addAll(head, slider);
        return group;
    }

    public void syncFromDraft() {
        updatingInternally = true;
        if (draft.getBatteryWeightGrams() <= 0) {
            draft.setBatteryWeightGrams(
                    CogCalculator.estimateBatteryWeightGrams(draft.getBatteryCells(), draft.getBatteryMah())
            );
        }
        batteryWeightField.setText(DroneProfile.formatNum(draft.getBatteryWeightGrams()));

        double clampedY = Math.max(-40.0, Math.min(40.0, draft.getBatteryOffsetYMm()));
        draft.setBatteryOffsetYMm(clampedY);
        batteryOffsetSlider.setValue(clampedY);
        sliderValueLabel.setText(formatSignedMm(clampedY));

        double clampedZ = Math.max(-45.0, Math.min(45.0, draft.getBatteryOffsetZMm()));
        draft.setBatteryOffsetZMm(clampedZ);
        batteryZSlider.setValue(clampedZ);
        batteryZValLabel.setText(formatSignedMm(clampedZ));

        boolean hasCam = draft.isHasActionCam();
        camZGroup.setDisable(!hasCam);
        double clampedCamZ = hasCam ? Math.max(0.0, Math.min(45.0, draft.getCamOffsetZMm())) : 0.0;
        draft.setCamOffsetZMm(clampedCamZ);
        camZSlider.setValue(clampedCamZ);
        camZValLabel.setText(formatSignedMm(clampedCamZ));

        updatingInternally = false;
        recalculateAndRedraw();
    }

    private void recalculateAndRedraw() {
        lastResult = CogCalculator.calculate(draft);
        draft.setCogOffsetX(0.0);
        draft.setCogOffsetY(lastResult.cogOffsetYMm());
        draft.setCogOffsetZ(lastResult.cogOffsetZMm());

        cogCanvas.updateState(draft, lastResult);
        sideCanvas.updateState(draft, lastResult);

        offsetReadoutLabel.setText(String.format("%s  |  Z: %+.1f mm",
                lastResult.offsetText(), lastResult.cogOffsetZMm()));
        recommendationLabel.setText(lastResult.recommendationText());
        verticalNoteLabel.setText(lastResult.verticalNote());

        statusBadgeLabel.setText(lastResult.status().getLabel());
        statusBadgeLabel.getStyleClass().removeAll("status-badge-ideal", "status-badge-warn", "status-badge-danger");
        if (lastResult.status() == BalanceStatus.IDEAL) {
            statusBadgeLabel.getStyleClass().add("status-badge-ideal");
        } else if (lastResult.status() == BalanceStatus.SLIGHT_SHIFT) {
            statusBadgeLabel.getStyleClass().add("status-badge-warn");
        } else {
            statusBadgeLabel.getStyleClass().add("status-badge-danger");
        }

        massBreakdownLabel.setText(String.format(
                "Gövde+Motor: %.0fg  |  Bat: %.0fg  |  Kam: %.0fg",
                lastResult.remainingMassGrams(),
                lastResult.batteryWeightGrams(),
                lastResult.cameraWeightGrams()
        ));
    }

    private double parsePositiveDouble(String raw) {
        if (raw == null || raw.isBlank()) return Double.NaN;
        try {
            double v = Double.parseDouble(raw.trim().replace(',', '.'));
            return v > 0 ? v : Double.NaN;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private String formatSignedMm(double value) {
        if (Math.abs(value) < 0.05) return "0.0 mm";
        return String.format("%+.1f mm", value);
    }
}
