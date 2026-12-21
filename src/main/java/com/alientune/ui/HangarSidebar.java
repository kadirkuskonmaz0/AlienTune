package com.alientune.ui;

import com.alientune.model.DroneProfile;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.List;
import java.util.function.Consumer;

/**
 * Fixed slim left sidebar displaying persisted drone profiles from hangar/ and "+ Yeni İHA Ekle".
 */
public class HangarSidebar extends VBox {
    private final VBox listBox;
    private final Label countLabel;
    private final Consumer<DroneProfile> onSelectProfile;
    private final Runnable onAddDrone;
    private final Runnable onOpenTools;
    private final Runnable onExportBackup;
    private final Runnable onImportBackup;
    private DroneProfile selectedProfile;
    private boolean wizardActive = false;

    public HangarSidebar(Consumer<DroneProfile> onSelectProfile,
                         Runnable onAddDrone,
                         Runnable onOpenTools,
                         Runnable onExportBackup,
                         Runnable onImportBackup) {
        this.onSelectProfile = onSelectProfile;
        this.onAddDrone = onAddDrone;
        this.onOpenTools = onOpenTools;
        this.onExportBackup = onExportBackup;
        this.onImportBackup = onImportBackup;

        getStyleClass().add("hangar-sidebar");
        setPadding(new Insets(18, 14, 16, 14));
        setSpacing(14);

        HBox header = new HBox(8);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("HANGAR");
        title.getStyleClass().add("sidebar-section-label");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        countLabel = new Label("00");
        countLabel.getStyleClass().add("sidebar-count-label");
        header.getChildren().addAll(title, spacer, countLabel);

        listBox = new VBox(8);
        ScrollPane scroll = new ScrollPane(listBox);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox footer = new VBox(8);
        Button addBtn = new Button("+ Yeni İHA Ekle");
        addBtn.getStyleClass().add("btn-add-drone");
        addBtn.setMaxWidth(Double.MAX_VALUE);
        addBtn.setFocusTraversable(false);
        addBtn.setOnAction(e -> this.onAddDrone.run());
        Animations.installHoverLift(addBtn, 1.015);

        HBox backupRow = new HBox(6);
        Button exportBtn = new Button("YEDEKLE");
        exportBtn.getStyleClass().add("btn-secondary");
        exportBtn.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 9.5px; -fx-padding: 6 6 6 6;");
        exportBtn.setMaxWidth(Double.MAX_VALUE);
        exportBtn.setFocusTraversable(false);
        HBox.setHgrow(exportBtn, Priority.ALWAYS);
        exportBtn.setOnAction(e -> {
            if (this.onExportBackup != null) this.onExportBackup.run();
        });

        Button importBtn = new Button("YEDEKTEN YÜKLE");
        importBtn.getStyleClass().add("btn-secondary");
        importBtn.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 9px; -fx-padding: 6 6 6 6;");
        importBtn.setMaxWidth(Double.MAX_VALUE);
        importBtn.setFocusTraversable(false);
        HBox.setHgrow(importBtn, Priority.ALWAYS);
        importBtn.setOnAction(e -> {
            if (this.onImportBackup != null) this.onImportBackup.run();
        });
        backupRow.getChildren().addAll(exportBtn, importBtn);

        Button toolsBtn = new Button("ARAÇLAR / SÜRÜCÜ");
        toolsBtn.getStyleClass().add("btn-secondary");
        toolsBtn.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 10.5px; -fx-padding: 7 12 7 12;");
        toolsBtn.setMaxWidth(Double.MAX_VALUE);
        toolsBtn.setFocusTraversable(false);
        toolsBtn.setOnAction(e -> {
            if (this.onOpenTools != null) this.onOpenTools.run();
        });

        Label hint = new Label("JSON // HANGAR/");
        hint.getStyleClass().add("mono-muted");
        hint.setStyle("-fx-font-size: 9px;");
        hint.setMaxWidth(Double.MAX_VALUE);
        hint.setAlignment(Pos.CENTER);

        footer.getChildren().addAll(addBtn, backupRow, toolsBtn, hint);

        getChildren().addAll(header, scroll, footer);
    }

    public void setProfiles(List<DroneProfile> profiles, DroneProfile selected, boolean wizardActive) {
        this.selectedProfile = selected;
        this.wizardActive = wizardActive;
        countLabel.setText(String.format("%02d", profiles.size()));
        listBox.getChildren().clear();

        if (profiles.isEmpty()) {
            VBox emptyBox = new VBox(6);
            emptyBox.getStyleClass().add("empty-state-box");
            emptyBox.setPadding(new Insets(16, 12, 16, 12));
            emptyBox.setAlignment(Pos.CENTER);

            Label emptyTitle = new Label("Hangar boş");
            emptyTitle.getStyleClass().add("hangar-item-name");
            emptyTitle.setStyle("-fx-text-fill: #9A9A9A; -fx-font-size: 11px;");

            Label emptySub = new Label("İlk İHA'nı ekle");
            emptySub.getStyleClass().add("hangar-item-meta");

            emptyBox.getChildren().addAll(emptyTitle, emptySub);
            listBox.getChildren().add(emptyBox);
            Animations.fadeSlideIn(emptyBox, 6, Duration.millis(220), Duration.ZERO);
            return;
        }

        int idx = 0;
        for (DroneProfile profile : profiles) {
            HBox card = createProfileCard(profile);
            listBox.getChildren().add(card);
            Animations.fadeSlideIn(card, 6, Duration.millis(220), Duration.millis(idx * 35L));
            idx++;
        }
    }

    private HBox createProfileCard(DroneProfile profile) {
        HBox card = new HBox(10);
        card.getStyleClass().add("hangar-item");
        boolean isSelected = !wizardActive && selectedProfile != null
                && profile.getId().equals(selectedProfile.getId());
        if (isSelected) {
            card.getStyleClass().add("hangar-item-selected");
        }
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(9, 10, 9, 10));

        BlueprintCanvas mini = new BlueprintCanvas(36, 36);
        mini.setFrameType(profile.getFrameType());
        mini.setSelected(isSelected);

        VBox info = new VBox(2);
        Label nameLabel = new Label(profile.getName());
        nameLabel.getStyleClass().add("hangar-item-name");
        nameLabel.setMaxWidth(140);

        Label metaLabel = new Label(profile.getSidebarMeta());
        metaLabel.getStyleClass().add("hangar-item-meta");
        metaLabel.setMaxWidth(140);

        info.getChildren().addAll(nameLabel, metaLabel);
        card.getChildren().addAll(mini, info);

        card.setOnMouseClicked(e -> onSelectProfile.accept(profile));
        return card;
    }
}
