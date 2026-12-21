package com.alientune.ui;

import com.alientune.service.DriverFixerService;
import com.alientune.service.DriverFixerService.DeviceBadge;
import com.alientune.service.DriverFixerService.UsbDeviceEntry;
import javafx.concurrent.Task;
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
 * Minimalist dark USB / DFU device scanner & driver repair view
 * accessible from "ARAÇLAR / SÜRÜCÜ" in the Hangar sidebar.
 */
public class DriverToolsView extends VBox {
    private final DriverFixerService driverService = new DriverFixerService();
    private final VBox deviceListBox;
    private final Label statusArea;
    private final Button scanBtn;
    private final Consumer<String> onToast;

    public DriverToolsView(Consumer<String> onToast) {
        this.onToast = onToast;
        setPadding(new Insets(24, 32, 22, 32));
        setSpacing(16);

        // Header
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        VBox titleBlock = new VBox(4);
        Label kicker = new Label("ARAÇLAR // USB & DFU SÜRÜCÜ ONARIM");
        kicker.getStyleClass().add("page-kicker");
        Label title = new Label("USB / DFU ve Sürücü Yöneticisi");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("Bağlı STM32 Bootloader (0483:DF11) veya sürücü hatası olan cihazları tarayın ve tek tıkla onarın.");
        subtitle.getStyleClass().add("page-subtitle");
        titleBlock.getChildren().addAll(kicker, title, subtitle);

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        scanBtn = new Button("USB / DFU Tara");
        scanBtn.getStyleClass().add("btn-primary");
        scanBtn.setFocusTraversable(false);
        scanBtn.setOnAction(e -> startScan());

        header.getChildren().addAll(titleBlock, sp, scanBtn);

        // Device Table Panel
        VBox tableCard = new VBox(8);
        tableCard.getStyleClass().add("panel");
        tableCard.setPadding(new Insets(14, 16, 14, 16));
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        HBox colHeader = new HBox(10);
        colHeader.setPadding(new Insets(0, 6, 6, 6));
        colHeader.setStyle("-fx-border-color: transparent transparent #242424 transparent; -fx-border-width: 0 0 1 0;");
        Label hName = new Label("CİHAZ ADI");
        hName.getStyleClass().add("field-label");
        hName.setPrefWidth(280);
        Label hId = new Label("INSTANCE ID / VID:PID");
        hId.getStyleClass().add("field-label");
        HBox.setHgrow(hId, Priority.ALWAYS);
        Label hStatus = new Label("DURUM");
        hStatus.getStyleClass().add("field-label");
        hStatus.setMinWidth(110);
        hStatus.setAlignment(Pos.CENTER_RIGHT);
        colHeader.getChildren().addAll(hName, hId, hStatus);

        deviceListBox = new VBox(6);
        ScrollPane scroll = new ScrollPane(deviceListBox);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        tableCard.getChildren().addAll(colHeader, scroll);

        // Action Buttons Bar
        HBox actionRow = new HBox(10);
        actionRow.setAlignment(Pos.CENTER_LEFT);

        Button fixBtn = new Button("DFU Sürücü Onar (pnputil)");
        fixBtn.getStyleClass().add("btn-primary");
        fixBtn.setFocusTraversable(false);
        fixBtn.setOnAction(e -> runRepair());

        Button zadigBtn = new Button("Zadig Başlat");
        zadigBtn.getStyleClass().add("btn-secondary");
        zadigBtn.setFocusTraversable(false);
        zadigBtn.setOnAction(e -> launchExternal("zadig.exe"));

        Button impulseBtn = new Button("ImpulseRC Driver Fixer");
        impulseBtn.getStyleClass().add("btn-secondary");
        impulseBtn.setFocusTraversable(false);
        impulseBtn.setOnAction(e -> launchExternal("ImpulseRC_Driver_Fixer.exe"));

        actionRow.getChildren().addAll(fixBtn, zadigBtn, impulseBtn);

        // Output / info strip
        VBox logBox = new VBox(4);
        logBox.getStyleClass().add("panel");
        logBox.setPadding(new Insets(12, 16, 12, 16));
        Label logTitle = new Label("İŞLEM DURUMU");
        logTitle.getStyleClass().add("field-label");
        statusArea = new Label("Hazır. Bağlı cihazları görmek için 'USB / DFU Tara' butonuna tıklayın.");
        statusArea.getStyleClass().add("mono-muted");
        statusArea.setStyle("-fx-text-fill: #D0D0D0; -fx-font-size: 11px;");
        statusArea.setWrapText(true);
        logBox.getChildren().addAll(logTitle, statusArea);

        getChildren().addAll(header, tableCard, actionRow, logBox);

        // Run initial scan automatically
        startScan();
    }

    private void startScan() {
        scanBtn.setDisable(true);
        statusArea.setText("Windows USB / PnP cihazları taranıyor...");
        deviceListBox.getChildren().clear();

        Task<List<UsbDeviceEntry>> task = new Task<>() {
            @Override
            protected List<UsbDeviceEntry> call() {
                return driverService.scanUsbDevices();
            }
        };

        task.setOnSucceeded(e -> {
            scanBtn.setDisable(false);
            List<UsbDeviceEntry> list = task.getValue();
            if (list.isEmpty()) {
                Label empty = new Label("Uçuş kontrolcüsü, STM32 DFU veya sürücü hatalı USB cihazı bulunamadı.");
                empty.getStyleClass().add("mono-muted");
                empty.setPadding(new Insets(18, 6, 18, 6));
                deviceListBox.getChildren().add(empty);
                statusArea.setText("Tarama tamamlandı — sorunlu veya DFU modunda cihaz tespit edilmedi.");
                return;
            }
            int idx = 0;
            for (UsbDeviceEntry dev : list) {
                HBox row = createDeviceRow(dev);
                deviceListBox.getChildren().add(row);
                Animations.fadeSlideIn(row, 6, Duration.millis(180), Duration.millis(idx * 25L));
                idx++;
            }
            statusArea.setText("Tarama tamamlandı: " + list.size() + " ilgili USB / Port cihazı listelendi.");
        });

        task.setOnFailed(e -> {
            scanBtn.setDisable(false);
            statusArea.setText("Tarama hatası: " + (task.getException() != null ? task.getException().getMessage() : "-"));
        });

        Thread t = new Thread(task, "alientune-usb-scan");
        t.setDaemon(true);
        t.start();
    }

    private HBox createDeviceRow(UsbDeviceEntry dev) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(8, 8, 8, 8));
        row.setStyle("-fx-background-color: #101010; -fx-border-color: #1F1F1F; -fx-border-width: 1px; -fx-border-radius: 2px;");

        Label name = new Label(dev.name());
        name.setStyle("-fx-text-fill: #F0F0F0; -fx-font-size: 11.5px;");
        name.setPrefWidth(280);
        name.setMaxWidth(280);

        Label inst = new Label(dev.instanceId());
        inst.getStyleClass().add("mono-muted");
        inst.setStyle("-fx-font-size: 9.5px;");
        HBox.setHgrow(inst, Priority.ALWAYS);

        Label badge = new Label(dev.badge().getLabel());
        badge.setMinWidth(110);
        badge.setAlignment(Pos.CENTER);
        badge.getStyleClass().add(switch (dev.badge()) {
            case READY -> "status-badge-ideal";
            case DFU_MODE -> "src-badge-override";
            case MISSING_DRIVER -> "status-badge-danger";
        });

        row.getChildren().addAll(name, inst, badge);
        return row;
    }

    private void runRepair() {
        statusArea.setText("DFU sürücü onarımı kontrol ediliyor...");
        Task<String> task = new Task<>() {
            @Override
            protected String call() {
                return driverService.repairDfuDriver();
            }
        };
        task.setOnSucceeded(e -> {
            String msg = task.getValue();
            statusArea.setText(msg);
            if (onToast != null) {
                onToast.accept(msg.lines().findFirst().orElse("İşlem tamamlandı."));
            }
        });
        Thread t = new Thread(task, "alientune-driver-fix");
        t.setDaemon(true);
        t.start();
    }

    private void launchExternal(String exeName) {
        String msg = driverService.launchTool(exeName);
        statusArea.setText(msg);
        if (onToast != null) {
            onToast.accept(msg.lines().findFirst().orElse(msg));
        }
    }
}
