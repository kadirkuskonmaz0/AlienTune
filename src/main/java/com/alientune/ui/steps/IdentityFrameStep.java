package com.alientune.ui.steps;

import com.alientune.model.DroneProfile;
import com.alientune.model.FcBackupSnapshot;
import com.alientune.model.FrameType;
import com.alientune.service.HangarService;
import com.alientune.service.SerialFcService;
import com.alientune.service.SerialFcService.PortInfo;
import com.alientune.ui.Animations;
import com.alientune.ui.BlueprintCanvas;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.EnumMap;
import java.util.Map;

/**
 * Step 1: Identity & Frame Type selection using blueprint top-down schematics.
 */
public class IdentityFrameStep extends VBox {
    private final DroneProfile draft;
    private final boolean isEditMode;
    private final TextField nameField;
    private final Label nameErrorLabel;
    private final Map<FrameType, VBox> cardMap = new EnumMap<>(FrameType.class);
    private final Map<FrameType, BlueprintCanvas> canvasMap = new EnumMap<>(FrameType.class);
    private final Map<FrameType, Label> badgeMap = new EnumMap<>(FrameType.class);

    public IdentityFrameStep(DroneProfile draft, boolean isEditMode) {
        this.draft = draft;
        this.isEditMode = isEditMode;
        setPadding(new Insets(18, 32, 14, 32));
        setSpacing(12);

        // Header
        VBox header = new VBox(3);
        Label kicker = new Label(isEditMode
                ? "DÜZENLEME // ADIM 01 / 05 // KİMLİK & GÖVDE"
                : "ADIM 01 / 05 // KİMLİK & GÖVDE");
        kicker.getStyleClass().add("page-kicker");
        Label title = new Label("Kimlik ve Gövde Tipi");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("İHA adını girin ve teknik blueprint kartlarından gövde geometrisini seçin.");
        subtitle.getStyleClass().add("page-subtitle");
        header.getChildren().addAll(kicker, title, subtitle);

        // Quad name field + optional USB FC Auto-Import bar
        HBox topInputRow = new HBox(16);
        topInputRow.setAlignment(Pos.BOTTOM_LEFT);

        VBox nameBox = new VBox(4);
        Label nameLabel = new Label("QUAD ADI");
        nameLabel.getStyleClass().add("field-label");
        nameField = new TextField(draft.getName());
        nameField.setPromptText("Örn: APEX 5\" FREESTYLE");
        nameField.setPrefWidth(270);
        nameErrorLabel = new Label();
        nameErrorLabel.getStyleClass().add("error-hint");
        nameErrorLabel.setVisible(false);
        nameErrorLabel.setManaged(false);
        nameField.textProperty().addListener((obs, o, n) -> {
            draft.setName(n);
            clearNameError();
        });
        nameBox.getChildren().addAll(nameLabel, nameField, nameErrorLabel);

        topInputRow.getChildren().add(nameBox);

        if (!isEditMode) {
            VBox importCard = buildFcAutoImportBar();
            HBox.setHgrow(importCard, Priority.ALWAYS);
            topInputRow.getChildren().add(importCard);
        }

        // Frame type blueprint cards grid (3 x 2) — compact height fits comfortably above footer
        VBox gridSection = new VBox(6);
        Label gridLabel = new Label("GÖVDE TİPİ (BLUEPRINT ŞEMALARI)");
        gridLabel.getStyleClass().add("field-label");

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);

        for (int c = 0; c < 3; c++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(33.33);
            cc.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(cc);
        }

        FrameType[] types = FrameType.values();
        for (int i = 0; i < types.length; i++) {
            FrameType type = types[i];
            VBox card = createFrameCard(type);
            grid.add(card, i % 3, i / 3);
            cardMap.put(type, card);
            Animations.fadeSlideIn(card, 10, Duration.millis(260), Duration.millis(i * 35L));
        }

        gridSection.getChildren().addAll(gridLabel, grid);
        getChildren().addAll(header, topInputRow, gridSection);

        updateSelectionUI(draft.getFrameType() != null ? draft.getFrameType() : FrameType.TRUE_X);
    }

    public boolean validateAndCollect() {
        String trimmed = nameField.getText() == null ? "" : nameField.getText().trim();
        if (trimmed.isEmpty()) {
            if (!nameField.getStyleClass().contains("input-error")) {
                nameField.getStyleClass().add("input-error");
            }
            nameErrorLabel.setText("Kaydetmeden önce bir Quad adı girin.");
            nameErrorLabel.setVisible(true);
            nameErrorLabel.setManaged(true);
            return false;
        }
        draft.setName(trimmed);
        clearNameError();
        return true;
    }

    public void focusAndShakeName() {
        nameField.requestFocus();
        Animations.shake(nameField);
    }

    private VBox buildFcAutoImportBar() {
        SerialFcService serialSvc = new SerialFcService();
        HangarService hangarSvc = new HangarService();

        VBox box = new VBox(5);
        box.getStyleClass().add("fc-bar");
        box.setPadding(new Insets(7, 10, 7, 10));

        Label lbl = new Label("USB'DE BAĞLI DRONE'DAN OTOMATİK OKU (OPSİYONEL)");
        lbl.getStyleClass().add("field-label");
        lbl.setStyle("-fx-font-size: 9px;");

        HBox row = new HBox(6);
        row.setAlignment(Pos.CENTER_LEFT);

        ComboBox<PortInfo> portBox = new ComboBox<>();
        portBox.setPromptText("COM Port");
        portBox.setMinWidth(130);
        portBox.setPrefWidth(155);
        portBox.getItems().setAll(serialSvc.listPorts());
        if (!portBox.getItems().isEmpty()) portBox.getSelectionModel().selectFirst();

        Label status = new Label();
        status.getStyleClass().add("mono-muted");
        status.setStyle("-fx-font-size: 9.5px;");

        Button readBtn = new Button("Tara, Yedekle ve Doldur");
        readBtn.getStyleClass().add("btn-secondary");
        readBtn.setStyle("-fx-padding: 5 10 5 10; -fx-font-size: 10px;");
        readBtn.setFocusTraversable(false);
        readBtn.setOnAction(e -> {
            PortInfo sel = portBox.getValue();
            if (sel == null) {
                status.setText("Aktif COM port yok.");
                return;
            }
            readBtn.setDisable(true);
            status.setText("Okunuyor...");
            Task<FcBackupSnapshot> task = new Task<>() {
                @Override
                protected FcBackupSnapshot call() {
                    FcBackupSnapshot snap = serialSvc.readFullSnapshot(sel.systemPortName(), null);
                    hangarSvc.saveBackupSnapshot(snap.getCraftName(), snap);
                    return snap;
                }
            };
            task.setOnSucceeded(ev -> {
                readBtn.setDisable(false);
                FcBackupSnapshot snap = task.getValue();
                draft.setInitialBackup(snap);
                if (snap.getCraftName() != null && !snap.getCraftName().isBlank()) {
                    draft.setName(snap.getCraftName());
                    nameField.setText(snap.getCraftName());
                }
                status.setText("✓ Yedeklendi (" + snap.getParsedSettings().size() + " ayar)");
                status.setStyle("-fx-font-size: 9.5px; -fx-text-fill: #F0F0F0;");
            });
            task.setOnFailed(ev -> {
                readBtn.setDisable(false);
                status.setText("Hata: " + (task.getException() != null ? task.getException().getMessage() : "-"));
            });
            Thread th = new Thread(task, "alientune-fc-import");
            th.setDaemon(true);
            th.start();
        });

        Button skipBtn = new Button("Atla");
        skipBtn.getStyleClass().add("btn-secondary");
        skipBtn.setStyle("-fx-padding: 5 9 5 9; -fx-font-size: 10px;");
        skipBtn.setFocusTraversable(false);
        skipBtn.setOnAction(e -> {
            box.setVisible(false);
            box.setManaged(false);
        });

        row.getChildren().addAll(portBox, readBtn, skipBtn, status);
        box.getChildren().addAll(lbl, row);
        return box;
    }

    private void clearNameError() {
        nameField.getStyleClass().remove("input-error");
        nameErrorLabel.setVisible(false);
        nameErrorLabel.setManaged(false);
    }

    private VBox createFrameCard(FrameType type) {
        VBox card = new VBox(6);
        card.getStyleClass().add("select-card");
        card.setPadding(new Insets(8, 10, 8, 10));
        card.setAlignment(Pos.CENTER);
        card.setPickOnBounds(true);

        HBox topRow = new HBox(6);
        topRow.setAlignment(Pos.CENTER_LEFT);
        topRow.setMouseTransparent(true);
        Label tag = new Label(type.getTag());
        tag.getStyleClass().add("card-subtitle");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label badge = new Label("SEÇİLİ");
        badge.getStyleClass().add("card-check-badge");
        badge.setVisible(false);
        badgeMap.put(type, badge);

        topRow.getChildren().addAll(tag, spacer, badge);

        BlueprintCanvas canvas = new BlueprintCanvas(192, 82);
        canvas.setFrameType(type);
        canvasMap.put(type, canvas);

        VBox canvasHolder = new VBox(canvas);
        canvasHolder.getStyleClass().add("blueprint-frame");
        canvasHolder.setAlignment(Pos.CENTER);
        canvasHolder.setPadding(new Insets(2));
        canvasHolder.setMouseTransparent(true);

        HBox bottomRow = new HBox(6);
        bottomRow.setAlignment(Pos.CENTER_LEFT);
        bottomRow.setMouseTransparent(true);
        Label title = new Label(type.getDisplayName());
        title.getStyleClass().add("card-title");

        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);

        Label diag = new Label(DroneProfile.formatNum(type.getDefaultDiagonal()) + " mm");
        diag.getStyleClass().add("card-subtitle");

        bottomRow.getChildren().addAll(title, sp2, diag);

        card.getChildren().addAll(topRow, canvasHolder, bottomRow);
        Animations.installHoverLift(card, 1.018);

        card.setOnMouseClicked(e -> {
            if (!isEditMode || draft.getFrameType() != type) {
                draft.applyFrameDefaults(type);
            } else {
                draft.setFrameType(type);
            }
            updateSelectionUI(type);
        });
        return card;
    }

    private void updateSelectionUI(FrameType selected) {
        for (FrameType type : FrameType.values()) {
            VBox card = cardMap.get(type);
            BlueprintCanvas canvas = canvasMap.get(type);
            Label badge = badgeMap.get(type);
            boolean isSel = type == selected;

            card.getStyleClass().remove("select-card-selected");
            if (isSel) {
                card.getStyleClass().add("select-card-selected");
            }
            badge.setVisible(isSel);
            canvas.setSelected(isSel);
        }
    }
}
