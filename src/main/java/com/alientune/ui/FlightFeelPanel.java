package com.alientune.ui;

import com.alientune.model.DroneProfile;
import com.alientune.model.FlightFeelProfile;
import com.alientune.model.FlightStyle;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Compact dark panel for the Continuous Handling Profile (s, d, t, w).
 * Provides animated preset buttons (SMOOTH / FREESTYLE / RACE), 3 feel sliders,
 * 1 highlighted blending weight slider (w), and live PID recalculation.
 */
public class FlightFeelPanel extends VBox {
    private final DroneProfile profile;
    private final Consumer<FlightFeelProfile> onApplyFeel;
    private Consumer<FlightFeelProfile> onPreviewFeel;

    private final Map<FlightStyle, Button> presetBtns = new EnumMap<>(FlightStyle.class);
    private final Slider sSlider;
    private final Slider dSlider;
    private final Slider tSlider;
    private final Slider wSlider;
    private final Label sValLbl;
    private final Label dValLbl;
    private final Label tValLbl;
    private final Label wValLbl;

    private boolean animating = false;

    public void setOnPreviewFeel(Consumer<FlightFeelProfile> onPreviewFeel) {
        this.onPreviewFeel = onPreviewFeel;
    }

    public FlightFeelPanel(DroneProfile profile, Consumer<FlightFeelProfile> onApplyFeel) {
        this.profile = profile;
        this.onApplyFeel = onApplyFeel;

        getStyleClass().add("panel");
        setPadding(new Insets(12, 16, 12, 16));
        setSpacing(10);

        FlightFeelProfile feel = profile.getFlightFeel();

        // Top row: Title + Preset buttons + Reset button
        HBox topRow = new HBox(8);
        topRow.setAlignment(Pos.CENTER_LEFT);

        Label title = new Label("UÇUŞ HİSSİ & YÖNLENDİRME");
        title.getStyleClass().add("field-label");

        HBox presetRow = new HBox(4);
        for (FlightStyle st : FlightStyle.values()) {
            Button btn = new Button(st.getDisplayName().toUpperCase());
            btn.getStyleClass().add("chip-btn");
            btn.setStyle("-fx-padding: 4 10 4 10; -fx-font-size: 9.5px;");
            btn.setFocusTraversable(false);
            btn.setOnAction(e -> applyPreset(st, true));
            presetBtns.put(st, btn);
            presetRow.getChildren().add(btn);
        }

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button resetBtn = new Button("Preset'e Sıfırla");
        resetBtn.getStyleClass().add("btn-secondary");
        resetBtn.setStyle("-fx-padding: 4 10 4 10; -fx-font-size: 10px;");
        resetBtn.setFocusTraversable(false);
        resetBtn.setOnAction(e -> {
            FlightStyle st = profile.getFlightStyle() != null ? profile.getFlightStyle() : FlightStyle.FREESTYLE;
            applyPreset(st, true);
        });

        Button applyBtn = new Button("Uygula & Yeniden Hesapla");
        applyBtn.getStyleClass().add("btn-primary");
        applyBtn.setStyle("-fx-padding: 4 12 4 12; -fx-font-size: 10px;");
        applyBtn.setFocusTraversable(false);
        applyBtn.setOnAction(e -> emitCurrent());

        topRow.getChildren().addAll(title, presetRow, sp, resetBtn, applyBtn);

        // 2x2 Grid of Sliders for compact layout
        HBox row1 = new HBox(18);
        SliderBundle sBundle = createSliderRow(
                "Tepki Keskinliği (Agresiflik)", "Yumuşak Geçiş", "Anlık Tepki",
                feel.getAggressiveness() * 100.0, false
        );
        sSlider = sBundle.slider;
        sValLbl = sBundle.valueLabel;

        SliderBundle dBundle = createSliderRow(
                "Sönümleme (Yumuşaklık)", "Keskin / Yarış", "İpeksi / Stabil",
                feel.getSmoothness() * 100.0, false
        );
        dSlider = dBundle.slider;
        dValLbl = dBundle.valueLabel;
        HBox.setHgrow(sBundle.box, Priority.ALWAYS);
        HBox.setHgrow(dBundle.box, Priority.ALWAYS);
        row1.getChildren().addAll(sBundle.box, dBundle.box);

        HBox row2 = new HBox(18);
        SliderBundle tBundle = createSliderRow(
                "Kilitlenme (Otorite)", "Serbest", "Beton Gibi",
                feel.getAuthority() * 100.0, false
        );
        tSlider = tBundle.slider;
        tValLbl = tBundle.valueLabel;

        SliderBundle wBundle = createSliderRow(
                "Tercih Önem Derecesi (Ağırlık w)", "Saf Fizik / Blackbox", "Maks. Manuel",
                feel.getInfluenceWeight() * 100.0, true
        );
        wSlider = wBundle.slider;
        wValLbl = wBundle.valueLabel;
        HBox.setHgrow(tBundle.box, Priority.ALWAYS);
        HBox.setHgrow(wBundle.box, Priority.ALWAYS);
        row2.getChildren().addAll(tBundle.box, wBundle.box);

        getChildren().addAll(topRow, row1, row2);
        highlightActivePreset(profile.getFlightStyle());
    }

    private record SliderBundle(VBox box, Slider slider, Label valueLabel) {}

    private SliderBundle createSliderRow(String titleText, String leftHint, String rightHint,
                                         double initialPct, boolean highlighted) {
        VBox box = new VBox(3);
        if (highlighted) {
            box.setPadding(new Insets(6, 10, 6, 10));
            box.setStyle("-fx-background-color: #151515; -fx-border-color: #3A3A3A; -fx-border-width: 1px; -fx-border-radius: 2px;");
        }

        HBox head = new HBox(6);
        head.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label(titleText);
        title.setStyle(highlighted
                ? "-fx-text-fill: #F0F0F0; -fx-font-size: 10.5px; -fx-font-weight: 700;"
                : "-fx-text-fill: #D0D0D0; -fx-font-size: 10.5px;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label valLbl = new Label(String.format("%.0f%%", initialPct));
        valLbl.getStyleClass().add("mono-value");
        valLbl.setStyle("-fx-font-size: 10.5px;");
        head.getChildren().addAll(title, sp, valLbl);

        Slider slider = new Slider(0.0, 100.0, initialPct);
        slider.setBlockIncrement(1.0);
        slider.valueProperty().addListener((obs, o, n) -> {
            valLbl.setText(String.format("%.0f%%", n.doubleValue()));
            if (!animating) {
                clearPresetHighlight();
                if (onPreviewFeel != null) {
                    onPreviewFeel.accept(currentFeel());
                }
            }
        });
        slider.setOnMouseReleased(e -> emitCurrent());

        HBox hints = new HBox();
        Label l = new Label(leftHint);
        l.getStyleClass().add("mono-muted");
        l.setStyle("-fx-font-size: 8.5px;");
        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);
        Label r = new Label(rightHint);
        r.getStyleClass().add("mono-muted");
        r.setStyle("-fx-font-size: 8.5px;");
        hints.getChildren().addAll(l, sp2, r);

        box.getChildren().addAll(head, slider, hints);
        return new SliderBundle(box, slider, valLbl);
    }

    private void applyPreset(FlightStyle style, boolean recalculate) {
        FlightFeelProfile target = FlightFeelProfile.fromPreset(style);
        profile.setFlightStyle(style);
        highlightActivePreset(style);

        animating = true;
        Timeline tl = new Timeline(
                new KeyFrame(Duration.millis(240),
                        new KeyValue(sSlider.valueProperty(), target.getAggressiveness() * 100.0, Animations.EASE_OUT),
                        new KeyValue(dSlider.valueProperty(), target.getSmoothness() * 100.0, Animations.EASE_OUT),
                        new KeyValue(tSlider.valueProperty(), target.getAuthority() * 100.0, Animations.EASE_OUT),
                        new KeyValue(wSlider.valueProperty(), target.getInfluenceWeight() * 100.0, Animations.EASE_OUT)
                )
        );
        tl.setOnFinished(e -> {
            animating = false;
            if (recalculate) emitCurrent();
        });
        tl.play();
    }

    private FlightFeelProfile currentFeel() {
        return new FlightFeelProfile(
                sSlider.getValue() / 100.0,
                dSlider.getValue() / 100.0,
                tSlider.getValue() / 100.0,
                wSlider.getValue() / 100.0
        );
    }

    private void emitCurrent() {
        if (onApplyFeel != null) {
            onApplyFeel.accept(currentFeel());
        }
    }

    private void highlightActivePreset(FlightStyle active) {
        for (Map.Entry<FlightStyle, Button> entry : presetBtns.entrySet()) {
            entry.getValue().getStyleClass().remove("chip-btn-selected");
            if (entry.getKey() == active) {
                entry.getValue().getStyleClass().add("chip-btn-selected");
            }
        }
    }

    private void clearPresetHighlight() {
        for (Button btn : presetBtns.values()) {
            btn.getStyleClass().remove("chip-btn-selected");
        }
    }
}
