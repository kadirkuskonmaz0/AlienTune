package com.alientune.ui.steps;

import com.alientune.model.DroneProfile;
import com.alientune.model.Firmware;
import com.alientune.model.FlightFeelProfile;
import com.alientune.model.FlightStyle;
import com.alientune.ui.Animations;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.EnumMap;
import java.util.Map;

/**
 * Step 5: Flight Controller Firmware (Betaflight / INAV / ArduPilot), Loop Frequency (Hz),
 * and Flight Style (Smooth / Freestyle / Race).
 */
public class ControllerModeStep extends VBox {
    private final DroneProfile draft;
    private final Map<Firmware, VBox> fwCards = new EnumMap<>(Firmware.class);
    private final Map<Firmware, Label> fwBadges = new EnumMap<>(Firmware.class);
    private final Map<FlightStyle, VBox> modeCards = new EnumMap<>(FlightStyle.class);
    private final Map<FlightStyle, Label> modeBadges = new EnumMap<>(FlightStyle.class);

    private final TextField loopFreqField;
    private final HBox loopFreqBox;
    private final Label errorLabel;

    public ControllerModeStep(DroneProfile draft) {
        this.draft = draft;
        setPadding(new Insets(22, 32, 18, 32));
        setSpacing(16);

        VBox header = new VBox(4);
        Label kicker = new Label("ADIM 05 / 05 // KONTROLCÜ & HEDEF");
        kicker.getStyleClass().add("page-kicker");
        Label title = new Label("Uçuş Kontrolcüsü ve Uçuş Modu");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("Yazılım platformunu, PID döngü frekansını ve uçuş karakteristiğini seçin.");
        subtitle.getStyleClass().add("page-subtitle");
        header.getChildren().addAll(kicker, title, subtitle);

        // Firmware selection (3 cards)
        VBox fwSection = new VBox(8);
        Label fwLabel = new Label("UÇUŞ KONTROLCÜSÜ YAZILIMI");
        fwLabel.getStyleClass().add("field-label");

        HBox fwRow = new HBox(12);
        int fwIdx = 0;
        for (Firmware fw : Firmware.values()) {
            VBox card = createOptionCard(
                    fw.getDisplayName(), fw.getTag(), fw.getDescription(),
                    fw, fwCards, fwBadges,
                    () -> {
                        draft.setFirmware(fw);
                        draft.setLoopFreqHz(fw.getDefaultLoopFreqHz());
                        updateSelection(fwCards, fwBadges, fw);
                        syncLoopFreq();
                    }
            );
            HBox.setHgrow(card, Priority.ALWAYS);
            fwRow.getChildren().add(card);
            Animations.fadeSlideIn(card, 8, Duration.millis(250), Duration.millis(fwIdx * 35L));
            fwIdx++;
        }
        fwSection.getChildren().addAll(fwLabel, fwRow);

        // Loop frequency row
        VBox freqSection = new VBox(6);
        Label freqLabel = new Label("PID DÖNGÜ FREKANSI (LOOP FREQ)");
        freqLabel.getStyleClass().add("field-label");
        HBox freqRow = new HBox(10);
        freqRow.setAlignment(Pos.CENTER_LEFT);

        loopFreqBox = new HBox();
        loopFreqBox.getStyleClass().add("input-box");
        loopFreqBox.setAlignment(Pos.CENTER_LEFT);
        loopFreqBox.setMaxWidth(180);
        loopFreqField = new TextField(String.valueOf(draft.getLoopFreqHz()));
        loopFreqField.setPrefWidth(120);
        loopFreqField.focusedProperty().addListener((obs, o, focused) -> {
            loopFreqBox.getStyleClass().remove("input-box-focused");
            if (focused) loopFreqBox.getStyleClass().add("input-box-focused");
        });
        loopFreqField.textProperty().addListener((obs, o, n) -> clearLoopError());
        Label hzTag = new Label("Hz");
        hzTag.getStyleClass().add("unit-tag");
        loopFreqBox.getChildren().addAll(loopFreqField, hzTag);

        freqRow.getChildren().add(loopFreqBox);
        for (int preset : new int[]{400, 2000, 4000, 8000}) {
            Button chip = new Button(preset + " Hz");
            chip.getStyleClass().add("chip-btn");
            chip.setFocusTraversable(false);
            chip.setOnAction(e -> {
                draft.setLoopFreqHz(preset);
                loopFreqField.setText(String.valueOf(preset));
                clearLoopError();
            });
            freqRow.getChildren().add(chip);
        }
        errorLabel = new Label();
        errorLabel.getStyleClass().add("error-hint");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        freqSection.getChildren().addAll(freqLabel, freqRow, errorLabel);

        // Flight style selection
        VBox modeSection = new VBox(8);
        Label modeLabel = new Label("UÇUŞ MODU KARAKTERİSTİĞİ");
        modeLabel.getStyleClass().add("field-label");

        HBox modeRow = new HBox(12);
        int modeIdx = 0;
        for (FlightStyle style : FlightStyle.values()) {
            VBox card = createOptionCard(
                    style.getDisplayName(), style.getTag(), style.getDescription(),
                    style, modeCards, modeBadges,
                    () -> {
                        draft.setFlightStyle(style);
                        draft.setFlightFeel(FlightFeelProfile.fromPreset(style));
                        updateSelection(modeCards, modeBadges, style);
                    }
            );
            HBox.setHgrow(card, Priority.ALWAYS);
            modeRow.getChildren().add(card);
            Animations.fadeSlideIn(card, 8, Duration.millis(250), Duration.millis(90 + modeIdx * 35L));
            modeIdx++;
        }
        modeSection.getChildren().addAll(modeLabel, modeRow);

        getChildren().addAll(header, fwSection, freqSection, modeSection);

        updateSelection(fwCards, fwBadges, draft.getFirmware());
        updateSelection(modeCards, modeBadges, draft.getFlightStyle());
    }

    public boolean validateAndCollect() {
        clearLoopError();
        try {
            int hz = Integer.parseInt(loopFreqField.getText().trim());
            if (hz <= 0) throw new NumberFormatException("non-positive");
            draft.setLoopFreqHz(hz);
            return true;
        } catch (Exception e) {
            if (!loopFreqBox.getStyleClass().contains("input-error")) {
                loopFreqBox.getStyleClass().add("input-error");
            }
            errorLabel.setText("Geçerli bir PID döngü frekansı (Hz) girin.");
            errorLabel.setVisible(true);
            errorLabel.setManaged(true);
            return false;
        }
    }

    private void syncLoopFreq() {
        loopFreqField.setText(String.valueOf(draft.getLoopFreqHz()));
        clearLoopError();
    }

    private void clearLoopError() {
        loopFreqBox.getStyleClass().remove("input-error");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }

    private <T extends Enum<T>> VBox createOptionCard(String titleText, String tagText, String description,
                                                      T key, Map<T, VBox> cardMap, Map<T, Label> badgeMap,
                                                      Runnable onSelect) {
        VBox card = new VBox(7);
        card.getStyleClass().add("select-card");
        card.setPadding(new Insets(14, 16, 14, 16));

        HBox top = new HBox(8);
        top.setAlignment(Pos.CENTER_LEFT);
        Label tag = new Label(tagText);
        tag.getStyleClass().add("card-subtitle");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label badge = new Label("SEÇİLİ");
        badge.getStyleClass().add("card-check-badge");
        badge.setVisible(false);
        top.getChildren().addAll(tag, spacer, badge);

        Label title = new Label(titleText);
        title.getStyleClass().add("page-title");
        title.setStyle("-fx-font-size: 15px;");

        Label desc = new Label(description);
        desc.getStyleClass().add("page-subtitle");
        desc.setWrapText(true);
        desc.setStyle("-fx-font-size: 11px;");

        card.getChildren().addAll(top, title, desc);
        Animations.installHoverLift(card, 1.015);
        card.setOnMouseClicked(e -> onSelect.run());

        cardMap.put(key, card);
        badgeMap.put(key, badge);
        return card;
    }

    private <T extends Enum<T>> void updateSelection(Map<T, VBox> cardMap, Map<T, Label> badgeMap, T selectedKey) {
        for (Map.Entry<T, VBox> entry : cardMap.entrySet()) {
            boolean isSel = entry.getKey() == selectedKey;
            entry.getValue().getStyleClass().remove("select-card-selected");
            if (isSel) entry.getValue().getStyleClass().add("select-card-selected");
            badgeMap.get(entry.getKey()).setVisible(isSel);
        }
    }
}
