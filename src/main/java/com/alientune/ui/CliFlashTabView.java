package com.alientune.ui;

import com.alientune.engine.BetaflightCliExporter;
import com.alientune.model.DroneProfile;
import com.alientune.model.FcBackupSnapshot;
import com.alientune.model.PidResult;
import com.alientune.service.SerialFcService;
import com.alientune.service.SerialFcService.PortInfo;
import com.alientune.service.SerialFcService.VerifyResult;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Betaflight CLI tab with:
 *  - USB Serial FC connection strip & safety verification ('#' + 'version')
 *  - Smart Change Plan (Diff) table comparing initialBackup vs calculatedPid
 *  - Optional [HAZIR BLACKBOX KULLANILDI] badge
 *  - 'Seçili Değişiklikleri CLI / Karta Hazırla' & 'İlk Yedeğe Geri Dön (Restore Backup)'
 *  - CLI Export TextArea + live black Serial Console Log
 */
public class CliFlashTabView extends ScrollPane {
    private static class DiffRow {
        final CheckBox check;
        final String key;
        final String recommendedVal;

        DiffRow(CheckBox check, String key, String recommendedVal) {
            this.check = check;
            this.key = key;
            this.recommendedVal = recommendedVal;
        }
    }

    private final SerialFcService serialService = new SerialFcService();
    private final DroneProfile profile;
    private final PidResult pid;
    private final Consumer<String> onSaveDiff;
    private final Consumer<Runnable> onConfirmFlash;
    private final Consumer<String> onToast;

    private final ComboBox<PortInfo> portCombo;
    private final Button verifyBtn;
    private final Button diffBtn;
    private final Button flashBtn;
    private final Button restoreBtn;
    private final Label statusBadge;
    private final TextArea cliArea;
    private final TextArea consoleArea;
    private final List<DiffRow> diffRows = new ArrayList<>();

    private boolean verified = false;
    private String verifiedPortName = null;
    private String activeCliScript;

    public CliFlashTabView(DroneProfile profile,
                           PidResult pid,
                           Consumer<String> onSaveDiff,
                           Consumer<Runnable> onConfirmFlash,
                           Consumer<String> onToast) {
        this.profile = profile;
        this.pid = pid;
        this.onSaveDiff = onSaveDiff;
        this.onConfirmFlash = onConfirmFlash;
        this.onToast = onToast;

        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        setVbarPolicy(ScrollBarPolicy.AS_NEEDED);

        VBox root = new VBox(10);
        root.setPadding(new Insets(8, 2, 16, 0));

        this.activeCliScript = BetaflightCliExporter.export(profile, pid);

        // 1. FC Connection Strip
        HBox fcBar = new HBox(8);
        fcBar.getStyleClass().add("fc-bar");
        fcBar.setAlignment(Pos.CENTER_LEFT);

        portCombo = new ComboBox<>();
        portCombo.setPromptText("COM Port Seç");
        portCombo.setMinWidth(175);
        portCombo.setPrefWidth(200);
        portCombo.valueProperty().addListener((obs, o, n) -> {
            if (n == null || !n.systemPortName().equals(verifiedPortName)) {
                setVerified(false, null);
            }
        });

        Button refreshBtn = new Button("Yenile");
        refreshBtn.getStyleClass().add("btn-secondary");
        refreshBtn.setStyle("-fx-padding: 5 10 5 10; -fx-font-size: 10.5px;");
        refreshBtn.setFocusTraversable(false);
        refreshBtn.setOnAction(e -> refreshPorts());

        verifyBtn = new Button("Bağlan / Doğrula");
        verifyBtn.getStyleClass().add("btn-secondary");
        verifyBtn.setStyle("-fx-padding: 5 11 5 11; -fx-font-size: 10.5px;");
        verifyBtn.setFocusTraversable(false);
        verifyBtn.setOnAction(e -> runVerify());

        diffBtn = new Button("Mevcut Diff'i Oku");
        diffBtn.getStyleClass().add("btn-secondary");
        diffBtn.setStyle("-fx-padding: 5 11 5 11; -fx-font-size: 10.5px;");
        diffBtn.setFocusTraversable(false);
        diffBtn.setDisable(true);
        diffBtn.setOnAction(e -> runReadDiff());

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        statusBadge = new Label("BAĞLI DEĞİL");
        statusBadge.getStyleClass().add("status-badge-warn");

        flashBtn = new Button("PID'leri Karta Yaz");
        flashBtn.getStyleClass().add("btn-primary");
        flashBtn.setStyle("-fx-padding: 5 13 5 13; -fx-font-size: 10.5px;");
        flashBtn.setFocusTraversable(false);
        flashBtn.setDisable(true);
        flashBtn.setOnAction(e -> {
            if (!verified || verifiedPortName == null) return;
            onConfirmFlash.accept(() -> runFlash(activeCliScript));
        });

        fcBar.getChildren().addAll(portCombo, refreshBtn, verifyBtn, diffBtn, sp, statusBadge, flashBtn);

        // 2. Smart Change Plan (Diff) & Backup Panel
        VBox diffCard = buildChangePlanPanel();

        // 3. CLI Export Top Bar + TextArea
        cliArea = new TextArea(activeCliScript);
        cliArea.setEditable(false);
        cliArea.setWrapText(false);
        cliArea.getStyleClass().add("cli-console");
        cliArea.setPrefHeight(175);

        HBox exportHeader = new HBox(10);
        exportHeader.setAlignment(Pos.CENTER_LEFT);
        Label cliLbl = new Label("ÜRETİLEN BETAFLIGHT CLI KOMUTLARI");
        cliLbl.getStyleClass().add("field-label");
        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);

        Button copyBtn = new Button("CLI Kopyala");
        copyBtn.getStyleClass().add("btn-secondary");
        copyBtn.setStyle("-fx-padding: 4 11 4 11; -fx-font-size: 10px;");
        copyBtn.setFocusTraversable(false);
        copyBtn.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(cliArea.getText());
            Clipboard.getSystemClipboard().setContent(content);
            if (onToast != null) onToast.accept("Betaflight CLI komutları panoya kopyalandı.");
        });
        exportHeader.getChildren().addAll(cliLbl, sp2, copyBtn);

        // 4. Live Serial Console Log
        Label consoleLbl = new Label("CANLI SERİ KONSOL LOGU (115200 BAUD)");
        consoleLbl.getStyleClass().add("field-label");

        consoleArea = new TextArea();
        consoleArea.setEditable(false);
        consoleArea.setWrapText(true);
        consoleArea.getStyleClass().add("cli-console");
        consoleArea.setPrefHeight(115);
        consoleArea.setPromptText("COM portu seçip 'Bağlan / Doğrula' butonuna tıklayın...");

        restoreBtn = findRestoreButton(diffCard);
        if (restoreBtn != null) {
            restoreBtn.setDisable(true);
        }

        root.getChildren().addAll(fcBar, diffCard, exportHeader, cliArea, consoleLbl, consoleArea);
        setContent(root);

        refreshPorts();
    }

    private Button findRestoreButton(VBox diffCard) {
        return (Button) diffCard.lookup("#restoreBackupBtn");
    }

    private VBox buildChangePlanPanel() {
        VBox card = new VBox(8);
        card.getStyleClass().add("panel");
        card.setPadding(new Insets(12, 14, 12, 14));

        HBox top = new HBox(8);
        top.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("YAPILACAK DEĞİŞİKLİKLER (DIFF) & YEDEK");
        title.getStyleClass().add("field-label");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        boolean hasLinkedBb = (profile.getLinkedBlackboxPath() != null && !profile.getLinkedBlackboxPath().isBlank())
                || (profile.getLastBlackboxPath() != null && !profile.getLastBlackboxPath().isBlank());
        if (hasLinkedBb) {
            Label bbBadge = new Label("[HAZIR BLACKBOX KULLANILDI]");
            bbBadge.getStyleClass().add("src-badge-bb");
            top.getChildren().add(title);
            top.getChildren().add(sp);
            top.getChildren().add(bbBadge);
        } else {
            top.getChildren().addAll(title, sp);
        }

        if (profile.getInitialBackup() != null) {
            Label bkBadge = new Label("YEDEK: " + profile.getInitialBackup().getFirmwareVersion());
            bkBadge.getStyleClass().add("title-badge");
            top.getChildren().add(bkBadge);
        }

        // Header row
        HBox headerRow = new HBox(8);
        headerRow.setPadding(new Insets(2, 6, 4, 6));
        headerRow.setStyle("-fx-border-color: transparent transparent #242424 transparent; -fx-border-width: 0 0 1 0;");
        headerRow.getChildren().addAll(
                colLbl("SEÇ", 36),
                colLbl("PARAMETRE", 160),
                colLbl("KARTTAKİ MEVCUT", 115),
                colLbl("ÖNERİLEN YENİ", 115),
                colLbl("GEREKÇE", 160)
        );

        VBox rowsBox = new VBox(3);
        Map<String, String> existing = profile.getInitialBackup() != null
                ? profile.getInitialBackup().getParsedSettings()
                : Map.of();

        String[][] items = {
                {"p_roll", String.valueOf(pid.getpRoll()), "Fizik/CoG & Uçuş Hissi"},
                {"i_roll", String.valueOf(pid.getiRoll()), "Uçuş Hissi (Otorite)"},
                {"d_roll", String.valueOf(pid.getdRoll()), "Step Response / Sönümleme"},
                {"d_min_roll", String.valueOf(pid.getdMinRoll()), "Step Response"},
                {"f_roll", String.valueOf(pid.getFfRoll()), "Uçuş Hissi (Agresiflik)"},
                {"p_pitch", String.valueOf(pid.getpPitch()), "Fizik/CoG (Iyy)"},
                {"d_pitch", String.valueOf(pid.getdPitch()), "Step Response / Sönümleme"},
                {"gyro_lpf1_static_hz", String.valueOf(pid.getGyroLpf1Hz()), hasLinkedBb ? "Blackbox FFT" : "Fizik/Gövde"},
                {"dterm_lpf1_static_hz", String.valueOf(pid.getDtermLpf1Hz()), hasLinkedBb ? "Blackbox FFT" : "Fizik/Gövde"}
        };

        diffRows.clear();
        for (String[] item : items) {
            String key = item[0];
            String rec = item[1];
            String reason = item[2];
            String curr = existing.getOrDefault(key, "—");

            CheckBox cb = new CheckBox();
            cb.setSelected(true);
            cb.setMinWidth(36);
            diffRows.add(new DiffRow(cb, key, rec));

            HBox r = new HBox(8);
            r.setAlignment(Pos.CENTER_LEFT);
            r.setPadding(new Insets(3, 6, 3, 6));

            Label kLbl = new Label(key);
            kLbl.getStyleClass().add("mono-value");
            kLbl.setStyle("-fx-font-size: 11px;");
            kLbl.setPrefWidth(160);

            Label cLbl = new Label(curr);
            cLbl.getStyleClass().add("mono-muted");
            cLbl.setStyle("-fx-font-size: 11px;");
            cLbl.setPrefWidth(115);

            Label nLbl = new Label(rec);
            nLbl.getStyleClass().add("mono-value");
            nLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #FFFFFF;");
            nLbl.setPrefWidth(115);

            Label reasonLbl = new Label(reason);
            reasonLbl.getStyleClass().add("mono-muted");
            reasonLbl.setStyle("-fx-font-size: 10px;");
            HBox.setHgrow(reasonLbl, Priority.ALWAYS);

            r.getChildren().addAll(cb, kLbl, cLbl, nLbl, reasonLbl);
            rowsBox.getChildren().add(r);
        }

        HBox actions = new HBox(8);
        actions.setAlignment(Pos.CENTER_LEFT);

        Button prepareBtn = new Button("Seçili Değişiklikleri CLI / Karta Hazırla");
        prepareBtn.getStyleClass().add("btn-secondary");
        prepareBtn.setStyle("-fx-padding: 5 12 5 12; -fx-font-size: 10.5px;");
        prepareBtn.setFocusTraversable(false);
        prepareBtn.setOnAction(e -> applySelectedToCli());

        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);

        Button rBtn = new Button("İlk Yedeğe Geri Dön (Restore Backup)");
        rBtn.setId("restoreBackupBtn");
        rBtn.getStyleClass().add("btn-danger");
        rBtn.setStyle("-fx-padding: 5 12 5 12; -fx-font-size: 10.5px;");
        rBtn.setFocusTraversable(false);
        rBtn.setOnAction(e -> {
            FcBackupSnapshot snap = profile.getInitialBackup();
            if (snap == null) {
                if (onToast != null) onToast.accept("Bu profil için kayıtlı ilk yedek bulunamadı.");
                return;
            }
            if (!verified || verifiedPortName == null) {
                if (onToast != null) onToast.accept("Geri yüklemek için önce karta bağlanıp doğrulayın.");
                return;
            }
            onConfirmFlash.accept(() -> runRestore(snap));
        });

        actions.getChildren().addAll(prepareBtn, sp2, rBtn);
        card.getChildren().addAll(top, headerRow, rowsBox, actions);
        return card;
    }

    private Label colLbl(String text, double width) {
        Label l = new Label(text);
        l.getStyleClass().add("field-label");
        l.setStyle("-fx-font-size: 9px;");
        l.setPrefWidth(width);
        return l;
    }

    private void applySelectedToCli() {
        StringBuilder sb = new StringBuilder();
        sb.append("# AlienTune // Seçili Değişiklik Planı\n");
        sb.append("# Profil: ").append(profile.getName()).append("\n\n");
        int count = 0;
        for (DiffRow row : diffRows) {
            if (row.check.isSelected()) {
                sb.append("set ").append(row.key).append(" = ").append(row.recommendedVal).append("\n");
                count++;
            }
        }
        sb.append("\n# save\n");
        activeCliScript = sb.toString();
        cliArea.setText(activeCliScript);
        if (onToast != null) onToast.accept(count + " seçili parametre CLI / yazma kuyruğuna hazırlandı.");
    }

    private void refreshPorts() {
        List<PortInfo> ports = serialService.listPorts(this::appendLog);
        portCombo.getItems().setAll(ports);
        if (!ports.isEmpty()) {
            portCombo.getSelectionModel().selectFirst();
            appendLog("[PORT] " + ports.size() + " aktif COM portu bulundu.");
        } else if (serialService.getLastNativeError() == null) {
            appendLog("[PORT] Aktif COM portu bulunamadı.");
        }
    }

    private void runVerify() {
        PortInfo selected = portCombo.getValue();
        if (selected == null) {
            appendLog("[UYARI] Lütfen önce bir COM portu seçin.");
            return;
        }
        String fw = profile.getFirmware() != null ? profile.getFirmware().getDisplayName() : "Betaflight";
        verifyBtn.setDisable(true);
        setVerified(false, null);

        Task<VerifyResult> task = new Task<>() {
            @Override
            protected VerifyResult call() {
                return serialService.connectAndVerify(selected.systemPortName(), fw, CliFlashTabView.this::appendLog);
            }
        };
        task.setOnSucceeded(e -> {
            verifyBtn.setDisable(false);
            VerifyResult res = task.getValue();
            setVerified(res.verified(), res.verified() ? selected.systemPortName() : null);
            if (onToast != null) {
                onToast.accept(res.verified()
                        ? "Kart doğrulandı: " + res.firmwareLine()
                        : "Doğrulama başarısız: " + res.firmwareLine());
            }
        });
        task.setOnFailed(e -> {
            verifyBtn.setDisable(false);
            appendLog("[HATA] " + (task.getException() != null ? task.getException().getMessage() : "Bilinmeyen hata"));
        });
        runDaemon(task, "alientune-serial-verify");
    }

    private void runReadDiff() {
        if (!verified || verifiedPortName == null) return;
        diffBtn.setDisable(true);
        Task<String> task = new Task<>() {
            @Override
            protected String call() {
                return serialService.readDiff(verifiedPortName, CliFlashTabView.this::appendLog);
            }
        };
        task.setOnSucceeded(e -> {
            diffBtn.setDisable(false);
            String diff = task.getValue();
            if (onSaveDiff != null) onSaveDiff.accept(diff);
            if (onToast != null) onToast.accept("Mevcut diff çıktısı profile kaydedildi.");
        });
        task.setOnFailed(e -> {
            diffBtn.setDisable(false);
            appendLog("[HATA] Diff okunamadı: " + (task.getException() != null ? task.getException().getMessage() : "-"));
        });
        runDaemon(task, "alientune-serial-diff");
    }

    private void runFlash(String cliScript) {
        flashBtn.setDisable(true);
        diffBtn.setDisable(true);
        verifyBtn.setDisable(true);
        if (restoreBtn != null) restoreBtn.setDisable(true);

        Task<Integer> task = new Task<>() {
            @Override
            protected Integer call() {
                return serialService.writeCliCommands(verifiedPortName, cliScript, CliFlashTabView.this::appendLog);
            }
        };
        task.setOnSucceeded(e -> {
            verifyBtn.setDisable(false);
            setVerified(false, null);
            int count = task.getValue();
            if (onToast != null) onToast.accept(count + " CLI komutu karta yazıldı ve kaydedildi.");
        });
        task.setOnFailed(e -> {
            verifyBtn.setDisable(false);
            setVerified(false, null);
            appendLog("[HATA] Yazma başarısız: " + (task.getException() != null ? task.getException().getMessage() : "-"));
        });
        runDaemon(task, "alientune-serial-flash");
    }

    private void runRestore(FcBackupSnapshot snapshot) {
        flashBtn.setDisable(true);
        if (restoreBtn != null) restoreBtn.setDisable(true);
        verifyBtn.setDisable(true);

        Task<Integer> task = new Task<>() {
            @Override
            protected Integer call() {
                return serialService.restoreSnapshot(verifiedPortName, snapshot, CliFlashTabView.this::appendLog);
            }
        };
        task.setOnSucceeded(e -> {
            verifyBtn.setDisable(false);
            setVerified(false, null);
            if (onToast != null) onToast.accept("İlk yedek karta geri yüklendi (" + task.getValue() + " komut).");
        });
        task.setOnFailed(e -> {
            verifyBtn.setDisable(false);
            setVerified(false, null);
            appendLog("[HATA] Geri yükleme başarısız: " + (task.getException() != null ? task.getException().getMessage() : "-"));
        });
        runDaemon(task, "alientune-serial-restore");
    }

    private void setVerified(boolean ok, String portName) {
        this.verified = ok;
        this.verifiedPortName = portName;
        flashBtn.setDisable(!ok);
        diffBtn.setDisable(!ok);
        if (restoreBtn != null) {
            restoreBtn.setDisable(!ok || profile.getInitialBackup() == null);
        }
        statusBadge.getStyleClass().removeAll("status-badge-ideal", "status-badge-warn");
        if (ok) {
            statusBadge.setText("DOĞRULANDI");
            statusBadge.getStyleClass().add("status-badge-ideal");
        } else {
            statusBadge.setText("BAĞLI DEĞİL");
            statusBadge.getStyleClass().add("status-badge-warn");
        }
    }

    private void appendLog(String line) {
        Platform.runLater(() -> {
            consoleArea.appendText(line + "\n");
            consoleArea.setScrollTop(Double.MAX_VALUE);
        });
    }

    private void runDaemon(Task<?> task, String name) {
        Thread t = new Thread(task, name);
        t.setDaemon(true);
        t.start();
    }
}
