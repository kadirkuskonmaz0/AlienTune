package com.alientune.ui.steps;

import com.alientune.model.BatteryPosition;
import com.alientune.model.DroneProfile;
import com.alientune.ui.BlueprintCanvas;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.EnumMap;
import java.util.Map;

/**
 * Step 2: Frame Geometry & Mass inputs (diagonal, armDx, armDy, AUW, motor weight,
 * action cam toggle & weight, battery position) with live blueprint overlay.
 */
public class GeometryStep extends VBox {
    private final DroneProfile draft;
    private final BlueprintCanvas previewCanvas;
    private final Label frameBadge;
    private final Label errorLabel;

    private final FieldHandle diagHandle;
    private final FieldHandle dxHandle;
    private final FieldHandle dyHandle;
    private final FieldHandle auwHandle;
    private final FieldHandle motorWHandle;
    private final CheckBox actionCamCheck;
    private final FieldHandle camWHandle;
    private final Map<BatteryPosition, Button> batPosButtons = new EnumMap<>(BatteryPosition.class);

    public GeometryStep(DroneProfile draft) {
        this.draft = draft;
        setPadding(new Insets(22, 32, 16, 32));
        setSpacing(14);

        VBox header = new VBox(4);
        Label kicker = new Label("ADIM 02 / 05 // GEOMETRİ & KÜTLE");
        kicker.getStyleClass().add("page-kicker");
        Label title = new Label("Gövde Geometrisi ve Kütle");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("Motor eksen mesafelerini, ağırlıkları, kamera ve batarya yerleşimini girin.");
        subtitle.getStyleClass().add("page-subtitle");
        header.getChildren().addAll(kicker, title, subtitle);

        HBox content = new HBox(20);
        VBox.setVgrow(content, Priority.ALWAYS);

        // Left: Scrollable compact form panel
        VBox form = new VBox(11);
        form.getStyleClass().add("panel");
        form.setPadding(new Insets(16));

        frameBadge = new Label();
        frameBadge.getStyleClass().add("title-badge");
        form.getChildren().add(frameBadge);

        diagHandle = createUnitField("DİYAGONAL MESAFE", "mm", form);
        HBox dxdyRow = new HBox(10);
        VBox dxCol = new VBox();
        VBox dyCol = new VBox();
        HBox.setHgrow(dxCol, Priority.ALWAYS);
        HBox.setHgrow(dyCol, Priority.ALWAYS);
        dxHandle = createUnitField("ARM DX", "mm", dxCol);
        dyHandle = createUnitField("ARM DY", "mm", dyCol);
        dxdyRow.getChildren().addAll(dxCol, dyCol);
        form.getChildren().add(dxdyRow);

        HBox weightRow = new HBox(10);
        VBox auwCol = new VBox();
        VBox motCol = new VBox();
        HBox.setHgrow(auwCol, Priority.ALWAYS);
        HBox.setHgrow(motCol, Priority.ALWAYS);
        auwHandle = createUnitField("AUW AĞIRLIK", "g", auwCol);
        motorWHandle = createUnitField("MOTOR AĞIRLIĞI", "g", motCol);
        weightRow.getChildren().addAll(auwCol, motCol);
        form.getChildren().add(weightRow);

        // Action cam toggle + weight
        actionCamCheck = new CheckBox("Aksiyon Kamerası Var");
        actionCamCheck.setSelected(draft.isHasActionCam());
        form.getChildren().add(actionCamCheck);

        camWHandle = createUnitField("KAMERA AĞIRLIĞI", "g", form);
        camWHandle.container.setDisable(!draft.isHasActionCam());
        actionCamCheck.selectedProperty().addListener((obs, o, selected) -> {
            draft.setHasActionCam(selected);
            camWHandle.container.setDisable(!selected);
            if (!selected) {
                camWHandle.clearError();
                camWHandle.field.setText("0");
            } else if (parseDouble(camWHandle.field.getText()) <= 0) {
                camWHandle.field.setText("150");
            }
        });

        // Battery position selector
        VBox batPosGroup = new VBox(5);
        Label batPosLbl = new Label("BATARYA KONUMU");
        batPosLbl.getStyleClass().add("field-label");
        HBox batPosRow = new HBox(8);
        for (BatteryPosition pos : BatteryPosition.values()) {
            Button btn = new Button(pos == BatteryPosition.TOP ? "TOP (ÜSTTE)" : "BOTTOM (ALTTA)");
            btn.getStyleClass().add("chip-btn");
            btn.setFocusTraversable(false);
            btn.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(btn, Priority.ALWAYS);
            btn.setOnAction(e -> {
                draft.setBatteryPosition(pos);
                double mag = Math.max(10.0, Math.abs(draft.getBatteryOffsetZMm()));
                draft.setBatteryOffsetZMm(pos == BatteryPosition.TOP ? mag : -mag);
                updateBatPosUI(pos);
            });
            batPosButtons.put(pos, btn);
            batPosRow.getChildren().add(btn);
        }
        batPosGroup.getChildren().addAll(batPosLbl, batPosRow);
        form.getChildren().add(batPosGroup);

        errorLabel = new Label();
        errorLabel.getStyleClass().add("error-hint");
        errorLabel.setWrapText(true);
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        form.getChildren().add(errorLabel);

        // Live blueprint updates on text change
        diagHandle.field.textProperty().addListener((obs, o, n) -> {
            diagHandle.clearError();
            refreshCanvas();
        });
        dxHandle.field.textProperty().addListener((obs, o, n) -> {
            dxHandle.clearError();
            refreshCanvas();
        });
        dyHandle.field.textProperty().addListener((obs, o, n) -> {
            dyHandle.clearError();
            refreshCanvas();
        });
        auwHandle.field.textProperty().addListener((obs, o, n) -> auwHandle.clearError());
        motorWHandle.field.textProperty().addListener((obs, o, n) -> motorWHandle.clearError());
        camWHandle.field.textProperty().addListener((obs, o, n) -> camWHandle.clearError());

        ScrollPane formScroll = new ScrollPane(form);
        formScroll.setFitToWidth(true);
        formScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        formScroll.setMinWidth(320);
        formScroll.setPrefWidth(340);

        // Right: Live Blueprint Dimension Preview
        VBox previewCard = new VBox();
        previewCard.getStyleClass().add("blueprint-frame");
        previewCard.setAlignment(Pos.CENTER);
        previewCard.setPadding(new Insets(8));
        HBox.setHgrow(previewCard, Priority.ALWAYS);

        previewCanvas = new BlueprintCanvas(460, 380);
        previewCanvas.setShowGrid(true);
        previewCanvas.setShowDimensions(true);
        previewCard.getChildren().add(previewCanvas);

        content.getChildren().addAll(formScroll, previewCard);
        getChildren().addAll(header, content);

        syncFromDraft();
    }

    public void syncFromDraft() {
        frameBadge.setText("ŞEMA: " + draft.getFrameType().getDisplayName().toUpperCase());
        diagHandle.field.setText(DroneProfile.formatNum(draft.getDiagonalMm()));
        dxHandle.field.setText(DroneProfile.formatNum(draft.getArmDxMm()));
        dyHandle.field.setText(DroneProfile.formatNum(draft.getArmDyMm()));
        auwHandle.field.setText(DroneProfile.formatNum(draft.getAuwGrams()));
        motorWHandle.field.setText(DroneProfile.formatNum(draft.getMotorWeightGrams()));
        actionCamCheck.setSelected(draft.isHasActionCam());
        camWHandle.field.setText(DroneProfile.formatNum(draft.getCamWeightGrams()));
        camWHandle.container.setDisable(!draft.isHasActionCam());
        updateBatPosUI(draft.getBatteryPosition());
        clearAllErrors();
        refreshCanvas();
    }

    public boolean validateAndCollect() {
        clearAllErrors();
        boolean valid = true;

        Double diag = validatePositiveDouble(diagHandle);
        Double dx = validatePositiveDouble(dxHandle);
        Double dy = validatePositiveDouble(dyHandle);
        Double auw = validatePositiveDouble(auwHandle);
        Double motW = validatePositiveDouble(motorWHandle);
        Double camW = 0.0;

        if (diag == null || dx == null || dy == null || auw == null || motW == null) {
            valid = false;
        }
        if (actionCamCheck.isSelected()) {
            Double parsed = validatePositiveDouble(camWHandle);
            if (parsed == null) valid = false;
            else camW = parsed;
        }

        if (!valid) {
            errorLabel.setText("Lütfen vurgulanan sayısal geometri alanlarına 0'dan büyük geçerli değerler girin.");
            errorLabel.setVisible(true);
            errorLabel.setManaged(true);
            return false;
        }

        draft.setDiagonalMm(diag);
        draft.setArmDxMm(dx);
        draft.setArmDyMm(dy);
        draft.setAuwGrams(auw);
        draft.setMotorWeightGrams(motW);
        draft.setHasActionCam(actionCamCheck.isSelected());
        draft.setCamWeightGrams(camW);
        return true;
    }

    private void updateBatPosUI(BatteryPosition selected) {
        for (Map.Entry<BatteryPosition, Button> entry : batPosButtons.entrySet()) {
            entry.getValue().getStyleClass().remove("chip-btn-selected");
            if (entry.getKey() == selected) {
                entry.getValue().getStyleClass().add("chip-btn-selected");
            }
        }
    }

    private void refreshCanvas() {
        previewCanvas.setFrameType(draft.getFrameType());
        previewCanvas.setDimensions(
                diagHandle.field.getText().trim(),
                dxHandle.field.getText().trim(),
                dyHandle.field.getText().trim()
        );
    }

    private Double validatePositiveDouble(FieldHandle handle) {
        double val = parseDouble(handle.field.getText());
        if (Double.isNaN(val) || val <= 0) {
            handle.setError();
            return null;
        }
        return val;
    }

    private double parseDouble(String raw) {
        if (raw == null || raw.isBlank()) return Double.NaN;
        try {
            return Double.parseDouble(raw.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private void clearAllErrors() {
        diagHandle.clearError();
        dxHandle.clearError();
        dyHandle.clearError();
        auwHandle.clearError();
        motorWHandle.clearError();
        camWHandle.clearError();
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }

    private FieldHandle createUnitField(String labelText, String unit, VBox parent) {
        VBox group = new VBox(4);
        Label label = new Label(labelText);
        label.getStyleClass().add("field-label");

        HBox box = new HBox();
        box.getStyleClass().add("input-box");
        box.setAlignment(Pos.CENTER_LEFT);

        TextField tf = new TextField();
        HBox.setHgrow(tf, Priority.ALWAYS);
        tf.focusedProperty().addListener((obs, o, focused) -> {
            box.getStyleClass().remove("input-box-focused");
            if (focused) box.getStyleClass().add("input-box-focused");
        });

        Label unitLbl = new Label(unit);
        unitLbl.getStyleClass().add("unit-tag");

        box.getChildren().addAll(tf, unitLbl);
        group.getChildren().addAll(label, box);
        parent.getChildren().add(group);
        return new FieldHandle(group, box, tf);
    }

    private static class FieldHandle {
        final VBox container;
        final HBox box;
        final TextField field;

        FieldHandle(VBox container, HBox box, TextField field) {
            this.container = container;
            this.box = box;
            this.field = field;
        }

        void setError() {
            if (!box.getStyleClass().contains("input-error")) {
                box.getStyleClass().add("input-error");
            }
        }

        void clearError() {
            box.getStyleClass().remove("input-error");
        }
    }
}
