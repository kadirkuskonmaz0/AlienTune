package com.alientune.ui.steps;

import com.alientune.model.DroneProfile;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.HashMap;
import java.util.Map;

/**
 * Step 4: Powertrain configuration (Battery S/mAh/C, Motor stator/KV, Propeller dia/pitch/blades).
 */
public class PowertrainStep extends VBox {
    private final DroneProfile draft;
    private final Map<Integer, Button> cellButtons = new HashMap<>();
    private final Map<Integer, Button> bladeButtons = new HashMap<>();

    private final FieldHandle mahHandle;
    private final FieldHandle cRatingHandle;
    private final FieldHandle kvHandle;
    private final FieldHandle statorHandle;
    private final FieldHandle propDiaHandle;
    private final FieldHandle propPitchHandle;
    private final Label errorLabel;

    public PowertrainStep(DroneProfile draft) {
        this.draft = draft;
        setPadding(new Insets(22, 32, 18, 32));
        setSpacing(16);

        VBox header = new VBox(4);
        Label kicker = new Label("ADIM 04 / 05 // GÜÇ & İTKİ");
        kicker.getStyleClass().add("page-kicker");
        Label title = new Label("Güç ve İtki Sistemi");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("Batarya, motor ve pervane teknik özelliklerini girin.");
        subtitle.getStyleClass().add("page-subtitle");
        header.getChildren().addAll(kicker, title, subtitle);

        HBox columns = new HBox(16);

        // Card 1: Battery
        VBox batteryCard = createSectionCard("01 // BATARYA");
        Label cellLbl = new Label("HÜCRE SAYISI (S)");
        cellLbl.getStyleClass().add("field-label");
        HBox cellRow = new HBox(6);
        for (int s : new int[]{3, 4, 6, 8}) {
            Button btn = createChip(s + "S", draft.getBatteryCells() == s);
            btn.setOnAction(e -> {
                draft.setBatteryCells(s);
                selectChip(cellButtons, s);
            });
            cellButtons.put(s, btn);
            HBox.setHgrow(btn, Priority.ALWAYS);
            btn.setMaxWidth(Double.MAX_VALUE);
            cellRow.getChildren().add(btn);
        }
        batteryCard.getChildren().addAll(cellLbl, cellRow);
        mahHandle = addUnitField(batteryCard, "KAPASİTE", String.valueOf(draft.getBatteryMah()), "mAh");
        cRatingHandle = addUnitField(batteryCard, "DEŞARJ ORANI (C)", String.valueOf(draft.getBatteryC()), "C");
        HBox.setHgrow(batteryCard, Priority.ALWAYS);

        // Card 2: Motor
        VBox motorCard = createSectionCard("02 // MOTOR");
        statorHandle = addUnitField(motorCard, "STATOR BOYUTU", draft.getMotorStator(), "mm");
        kvHandle = addUnitField(motorCard, "KV DEĞERİ", String.valueOf(draft.getMotorKv()), "KV");
        HBox.setHgrow(motorCard, Priority.ALWAYS);

        // Card 3: Propeller
        VBox propCard = createSectionCard("03 // PERVANE");
        propDiaHandle = addUnitField(propCard, "ÇAP", DroneProfile.formatNum(draft.getPropDiameterInch()), "in");
        propPitchHandle = addUnitField(propCard, "HATVE (PITCH)", DroneProfile.formatNum(draft.getPropPitch()), "in");

        Label bladeLbl = new Label("BIÇAK SAYISI");
        bladeLbl.getStyleClass().add("field-label");
        HBox bladeRow = new HBox(6);
        for (int b : new int[]{2, 3, 4}) {
            Button btn = createChip(b + " Bıçak", draft.getPropBlades() == b);
            btn.setOnAction(e -> {
                draft.setPropBlades(b);
                selectChip(bladeButtons, b);
            });
            bladeButtons.put(b, btn);
            HBox.setHgrow(btn, Priority.ALWAYS);
            btn.setMaxWidth(Double.MAX_VALUE);
            bladeRow.getChildren().add(btn);
        }
        propCard.getChildren().addAll(bladeLbl, bladeRow);
        HBox.setHgrow(propCard, Priority.ALWAYS);

        columns.getChildren().addAll(batteryCard, motorCard, propCard);

        errorLabel = new Label();
        errorLabel.getStyleClass().add("error-hint");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);

        HBox summaryStrip = new HBox(24);
        summaryStrip.getStyleClass().add("panel");
        summaryStrip.setPadding(new Insets(11, 16, 11, 16));
        summaryStrip.setAlignment(Pos.CENTER_LEFT);
        Label sumLabel = new Label("KAYIT NOTU: Tüm güç & itki değerleri JSON profiline kaydedilir "
                + "(hangar/<id>.json).");
        sumLabel.getStyleClass().add("mono-muted");
        sumLabel.setStyle("-fx-font-size: 10.5px;");
        summaryStrip.getChildren().add(sumLabel);

        getChildren().addAll(header, columns, errorLabel, summaryStrip);
    }

    public boolean validateAndCollect() {
        clearAllErrors();
        boolean valid = true;

        Integer mah = parsePositiveInt(mahHandle);
        Integer cRate = parsePositiveInt(cRatingHandle);
        Integer kv = parsePositiveInt(kvHandle);
        Double dia = parsePositiveDouble(propDiaHandle);
        Double pitch = parsePositiveDouble(propPitchHandle);
        String stator = statorHandle.field.getText() == null ? "" : statorHandle.field.getText().trim();

        if (stator.isEmpty()) {
            statorHandle.setError();
            valid = false;
        }
        if (mah == null || cRate == null || kv == null || dia == null || pitch == null) {
            valid = false;
        }

        if (!valid) {
            errorLabel.setText("Lütfen vurgulanan güç ve itki alanlarına geçerli değerler girin.");
            errorLabel.setVisible(true);
            errorLabel.setManaged(true);
            return false;
        }

        draft.setBatteryMah(mah);
        draft.setBatteryC(cRate);
        draft.setMotorStator(stator);
        draft.setMotorKv(kv);
        draft.setPropDiameterInch(dia);
        draft.setPropPitch(pitch);
        return true;
    }

    private Integer parsePositiveInt(FieldHandle handle) {
        try {
            int val = Integer.parseInt(handle.field.getText().trim());
            if (val <= 0) {
                handle.setError();
                return null;
            }
            return val;
        } catch (Exception e) {
            handle.setError();
            return null;
        }
    }

    private Double parsePositiveDouble(FieldHandle handle) {
        try {
            double val = Double.parseDouble(handle.field.getText().trim().replace(',', '.'));
            if (Double.isNaN(val) || val <= 0) {
                handle.setError();
                return null;
            }
            return val;
        } catch (Exception e) {
            handle.setError();
            return null;
        }
    }

    private void clearAllErrors() {
        mahHandle.clearError();
        cRatingHandle.clearError();
        kvHandle.clearError();
        statorHandle.clearError();
        propDiaHandle.clearError();
        propPitchHandle.clearError();
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }

    private VBox createSectionCard(String titleText) {
        VBox card = new VBox(12);
        card.getStyleClass().add("panel");
        card.setPadding(new Insets(18));
        card.setPrefWidth(250);

        Label heading = new Label(titleText);
        heading.getStyleClass().add("page-kicker");
        heading.setStyle("-fx-text-fill: #F0F0F0;");
        card.getChildren().add(heading);
        return card;
    }

    private FieldHandle addUnitField(VBox parent, String labelText, String initialValue, String unit) {
        VBox group = new VBox(5);
        Label label = new Label(labelText);
        label.getStyleClass().add("field-label");

        HBox box = new HBox();
        box.getStyleClass().add("input-box");
        box.setAlignment(Pos.CENTER_LEFT);

        TextField tf = new TextField(initialValue);
        HBox.setHgrow(tf, Priority.ALWAYS);
        tf.focusedProperty().addListener((obs, o, focused) -> {
            box.getStyleClass().remove("input-box-focused");
            if (focused) box.getStyleClass().add("input-box-focused");
        });
        FieldHandle handle = new FieldHandle(box, tf);
        tf.textProperty().addListener((obs, o, n) -> handle.clearError());

        Label unitLbl = new Label(unit);
        unitLbl.getStyleClass().add("unit-tag");

        box.getChildren().addAll(tf, unitLbl);
        group.getChildren().addAll(label, box);
        parent.getChildren().add(group);
        return handle;
    }

    private Button createChip(String text, boolean selected) {
        Button btn = new Button(text);
        btn.getStyleClass().add("chip-btn");
        if (selected) btn.getStyleClass().add("chip-btn-selected");
        btn.setFocusTraversable(false);
        return btn;
    }

    private void selectChip(Map<Integer, Button> group, int selectedKey) {
        for (Map.Entry<Integer, Button> entry : group.entrySet()) {
            entry.getValue().getStyleClass().remove("chip-btn-selected");
            if (entry.getKey() == selectedKey) {
                entry.getValue().getStyleClass().add("chip-btn-selected");
            }
        }
    }

    private static class FieldHandle {
        final HBox box;
        final TextField field;

        FieldHandle(HBox box, TextField field) {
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
