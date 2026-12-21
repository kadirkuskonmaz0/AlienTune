package com.alientune.ui;

import com.alientune.engine.CogCalculator;
import com.alientune.model.DroneProfile;
import com.alientune.ui.steps.CogBlueprintStep;
import com.alientune.ui.steps.ControllerModeStep;
import com.alientune.ui.steps.GeometryStep;
import com.alientune.ui.steps.IdentityFrameStep;
import com.alientune.ui.steps.PowertrainStep;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

import java.util.function.Consumer;

/**
 * 5-step Drone Setup Wizard container with animated StepIndicator,
 * scrollable center viewport (preventing footer clipping), directional
 * Fade+Slide step transitions, validation on save, and Edit/Create support.
 */
public class WizardView extends BorderPane {
    private static final int TOTAL_STEPS = 5;

    private final DroneProfile draft;
    private final StepIndicator stepIndicator;
    private final ScrollPane viewportScroll;
    private final StackPane viewport;
    private final Button backBtn;
    private final Button nextBtn;
    private final Button saveBtn;
    private final Label stepCounter;
    private final Consumer<DroneProfile> onSave;
    private final Runnable onCancel;

    private final IdentityFrameStep step1;
    private final GeometryStep step2;
    private final CogBlueprintStep step3;
    private final PowertrainStep step4;
    private final ControllerModeStep step5;
    private final Node[] steps;

    private int currentIndex = 0;
    private boolean transitioning = false;

    public WizardView(DroneProfile draft, boolean isEditMode,
                      Consumer<DroneProfile> onSave, Runnable onCancel) {
        this.draft = draft;
        this.onSave = onSave;
        this.onCancel = onCancel;

        stepIndicator = new StepIndicator();
        setTop(stepIndicator);

        step1 = new IdentityFrameStep(draft, isEditMode);
        step2 = new GeometryStep(draft);
        step3 = new CogBlueprintStep(draft);
        step4 = new PowertrainStep(draft);
        step5 = new ControllerModeStep(draft);
        steps = new Node[]{step1, step2, step3, step4, step5};

        viewport = new StackPane();
        viewport.setAlignment(Pos.TOP_LEFT);
        viewport.getChildren().add(steps[0]);

        // ScrollPane guarantees the bottom footer (Geri / İleri / Kaydet) is NEVER clipped
        viewportScroll = new ScrollPane(viewport);
        viewportScroll.setFitToWidth(true);
        viewportScroll.setFitToHeight(true);
        viewportScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        viewportScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        setCenter(viewportScroll);

        // Fixed pinned bottom navigation bar
        HBox footer = new HBox(12);
        footer.getStyleClass().add("wizard-footer");
        footer.setPadding(new Insets(12, 32, 12, 32));
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.setMinHeight(58);
        footer.setPrefHeight(58);
        footer.setMaxHeight(58);

        Button cancelBtn = new Button("İptal");
        cancelBtn.getStyleClass().add("btn-secondary");
        cancelBtn.setFocusTraversable(false);
        cancelBtn.setOnAction(e -> this.onCancel.run());

        stepCounter = new Label();
        stepCounter.getStyleClass().add("mono-muted");
        stepCounter.setStyle("-fx-font-size: 10.5px;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        backBtn = new Button("← Geri");
        backBtn.getStyleClass().add("btn-secondary");
        backBtn.setMinWidth(92);
        backBtn.setFocusTraversable(false);
        backBtn.setOnAction(e -> navigateTo(currentIndex - 1));

        nextBtn = new Button("İleri →");
        nextBtn.getStyleClass().add("btn-primary");
        nextBtn.setMinWidth(104);
        nextBtn.setFocusTraversable(false);
        nextBtn.setOnAction(e -> navigateTo(currentIndex + 1));

        saveBtn = new Button(isEditMode ? "Güncelle" : "Kaydet");
        saveBtn.getStyleClass().add("btn-primary");
        saveBtn.setMinWidth(112);
        saveBtn.setFocusTraversable(false);
        saveBtn.setOnAction(e -> handleSave());

        footer.getChildren().addAll(cancelBtn, stepCounter, spacer, backBtn, nextBtn, saveBtn);
        setBottom(footer);

        updateFooter();
        Animations.slideFadeHorizontal(steps[0], 24, Duration.millis(280));
    }

    private void handleSave() {
        // Validate every step before persisting to JSON
        if (!step1.validateAndCollect()) {
            navigateTo(0, step1::focusAndShakeName);
            return;
        }
        if (!step2.validateAndCollect()) {
            navigateTo(1);
            return;
        }
        if (!step4.validateAndCollect()) {
            navigateTo(3);
            return;
        }
        if (!step5.validateAndCollect()) {
            return;
        }
        // Ensure battery weight estimate & calculated CoG are always persisted accurately
        if (draft.getBatteryWeightGrams() <= 0) {
            draft.setBatteryWeightGrams(
                    CogCalculator.estimateBatteryWeightGrams(draft.getBatteryCells(), draft.getBatteryMah())
            );
        }
        CogCalculator.CogResult finalCog = CogCalculator.calculate(draft);
        draft.setCogOffsetX(0.0);
        draft.setCogOffsetY(finalCog.cogOffsetYMm());
        draft.setCogOffsetZ(finalCog.cogOffsetZMm());

        this.onSave.accept(draft.copy());
    }

    private void navigateTo(int targetIndex) {
        navigateTo(targetIndex, null);
    }

    private void navigateTo(int targetIndex, Runnable afterEnter) {
        if (transitioning || targetIndex < 0 || targetIndex >= TOTAL_STEPS || targetIndex == currentIndex) {
            if (targetIndex == currentIndex && afterEnter != null) {
                afterEnter.run();
            }
            return;
        }
        transitioning = true;
        boolean forward = targetIndex > currentIndex;
        Node outgoing = steps[currentIndex];
        Node incoming = steps[targetIndex];

        if (targetIndex == 1) step2.syncFromDraft();
        if (targetIndex == 2) step3.syncFromDraft();

        double exitX = forward ? -34 : 34;
        double enterX = forward ? 34 : -34;

        currentIndex = targetIndex;
        stepIndicator.setStep(currentIndex);
        updateFooter();
        viewportScroll.setVvalue(0);

        Animations.slideFadeOut(outgoing, exitX, Duration.millis(140), () -> {
            viewport.getChildren().setAll(incoming);
            Animations.slideFadeHorizontal(incoming, enterX, Duration.millis(240), () -> {
                transitioning = false;
                if (afterEnter != null) {
                    afterEnter.run();
                }
            });
        });
    }

    private void updateFooter() {
        stepCounter.setText(String.format("ADIM %02d / %02d", currentIndex + 1, TOTAL_STEPS));
        backBtn.setDisable(currentIndex == 0);

        boolean isLast = currentIndex == TOTAL_STEPS - 1;
        nextBtn.setVisible(!isLast);
        nextBtn.setManaged(!isLast);
        saveBtn.setVisible(isLast);
        saveBtn.setManaged(isLast);
    }
}
