package com.alientune.ui;

import com.alientune.engine.BetaflightCliExporter;
import com.alientune.engine.CogCalculator;
import com.alientune.engine.CogCalculator.CogResult;
import com.alientune.engine.PidOptimizer;
import com.alientune.engine.StepResponseSimulator;
import com.alientune.engine.StepResponseSimulator.Axis;
import com.alientune.engine.StepResponseSimulator.SimulationResult;
import com.alientune.model.DroneProfile;
import com.alientune.model.FlightFeelProfile;
import com.alientune.model.PidResult;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Tabbed drone profile summary & tuning screen:
 *   Tab 0: Özet & CoG (Blueprint, specs, Ixx/Iyy/TWR/Hover % cards)
 *   Tab 1: PID & Filtre Sonucu (Roll/Pitch/Yaw table, LPF Hz cards, technical feedback)
 *   Tab 2: Betaflight CLI (Dark console TextArea + one-click Copy)
 *   Tab 3: Blackbox & FFT (CSV parser, FFT spectrum, Step Response, Delta PID calibrator)
 */
public class DashboardView extends VBox {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
            .withZone(ZoneId.systemDefault());

    private final DroneProfile profile;
    private final Consumer<DroneProfile> onCalculatePid;
    private final BiConsumer<PidResult, String> onApplyCalibration;
    private final Consumer<DroneProfile> onOpenParamsDrawer;
    private final Consumer<String> onSaveDiff;
    private final Consumer<Runnable> onConfirmFlash;
    private final Consumer<FlightFeelProfile> onApplyFlightFeel;
    private final Consumer<String> onToast;
    private final StackPane tabViewport;
    private final Button tabOverviewBtn;
    private final Button tabPidBtn;
    private final Button tabCliBtn;
    private final Button tabBlackboxBtn;
    private int activeTabIndex = 0;

    public DashboardView(DroneProfile profile,
                         Consumer<DroneProfile> onEdit,
                         Consumer<DroneProfile> onDelete,
                         Consumer<DroneProfile> onCalculatePid,
                         BiConsumer<PidResult, String> onApplyCalibration,
                         Consumer<DroneProfile> onOpenParamsDrawer,
                         Consumer<String> onSaveDiff,
                         Consumer<Runnable> onConfirmFlash,
                         Consumer<FlightFeelProfile> onApplyFlightFeel,
                         String fcStatusText,
                         boolean fcConnected,
                         Runnable onScanFc,
                         Consumer<DroneProfile> onReadFromFc,
                         Consumer<String> onToast,
                         int initialTabIndex) {
        this.profile = profile;
        this.onCalculatePid = onCalculatePid;
        this.onApplyCalibration = onApplyCalibration;
        this.onOpenParamsDrawer = onOpenParamsDrawer;
        this.onSaveDiff = onSaveDiff;
        this.onConfirmFlash = onConfirmFlash;
        this.onApplyFlightFeel = onApplyFlightFeel;
        this.onToast = onToast;

        setPadding(new Insets(20, 32, 20, 32));
        setSpacing(14);

        // Header
        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);

        VBox titleBlock = new VBox(3);
        String shortId = profile.getId() != null
                ? profile.getId().substring(0, Math.min(8, profile.getId().length())).toUpperCase()
                : "PROFILE";
        Label kicker = new Label("HANGAR PROFİLİ // " + shortId);
        kicker.getStyleClass().add("page-kicker");

        Label title = new Label(profile.getName());
        title.getStyleClass().add("page-title");

        String fwName = profile.getFirmware() != null ? profile.getFirmware().getDisplayName() : "-";
        String styleName = profile.getFlightStyle() != null ? profile.getFlightStyle().getDisplayName().toUpperCase() : "-";
        String created = profile.getCreatedAt() != null ? DATE_FMT.format(profile.getCreatedAt()) : "-";
        Label subtitle = new Label(
                profile.getFrameType().getDisplayName() + " · " + fwName + " · " + styleName + " · " + created
        );
        subtitle.getStyleClass().add("page-subtitle");
        titleBlock.getChildren().addAll(kicker, title, subtitle);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // Live FC Status Badge (left of PID HESAPLA)
        Button fcBadgeBtn = new Button(fcConnected
                ? "● " + (fcStatusText != null && !fcStatusText.isBlank() ? fcStatusText : "BAĞLI")
                : "● BAĞLI DEĞİL");
        fcBadgeBtn.getStyleClass().add(fcConnected ? "fc-badge-online" : "fc-badge-offline");
        fcBadgeBtn.setFocusTraversable(false);
        fcBadgeBtn.setOnAction(e -> {
            if (onScanFc != null) onScanFc.run();
        });

        Button readFcBtn = new Button("OKU");
        readFcBtn.getStyleClass().add("btn-secondary");
        readFcBtn.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 11px; -fx-padding: 7 12 7 12;");
        readFcBtn.setFocusTraversable(false);
        readFcBtn.setOnAction(e -> {
            if (onReadFromFc != null) onReadFromFc.accept(profile);
        });

        Button calcBtn = new Button("PID HESAPLA");
        calcBtn.getStyleClass().add("btn-primary");
        calcBtn.setFocusTraversable(false);
        calcBtn.setOnAction(e -> this.onCalculatePid.accept(profile));

        Button editBtn = new Button("Düzenle");
        editBtn.getStyleClass().add("btn-secondary");
        editBtn.setFocusTraversable(false);
        editBtn.setOnAction(e -> onEdit.accept(profile));

        Button deleteBtn = new Button("Sil");
        deleteBtn.getStyleClass().add("btn-danger");
        deleteBtn.setFocusTraversable(false);
        deleteBtn.setOnAction(e -> onDelete.accept(profile));

        header.getChildren().addAll(titleBlock, spacer, fcBadgeBtn, readFcBtn, calcBtn, editBtn, deleteBtn);

        // Minimal tab bar
        HBox tabBar = new HBox(4);
        tabBar.getStyleClass().add("tab-bar");

        tabOverviewBtn = createTabButton("ÖZET & CoG", 0);
        tabPidBtn = createTabButton("PID & FİLTRE SONUCU", 1);
        tabCliBtn = createTabButton("BETAFLIGHT CLI", 2);
        tabBlackboxBtn = createTabButton("BLACKBOX & FFT", 3);
        tabBar.getChildren().addAll(tabOverviewBtn, tabPidBtn, tabCliBtn, tabBlackboxBtn);

        // Tab viewport
        tabViewport = new StackPane();
        tabViewport.setAlignment(Pos.TOP_LEFT);
        VBox.setVgrow(tabViewport, Priority.ALWAYS);

        getChildren().addAll(header, tabBar, tabViewport);

        selectTab(Math.max(0, Math.min(3, initialTabIndex)), false);
    }

    private Button createTabButton(String text, int index) {
        Button btn = new Button(text);
        btn.getStyleClass().add("tab-btn");
        btn.setFocusTraversable(false);
        btn.setOnAction(e -> selectTab(index, true));
        return btn;
    }

    private void selectTab(int index, boolean animate) {
        if (animate && index == activeTabIndex && !tabViewport.getChildren().isEmpty()) {
            return;
        }
        boolean forward = index >= activeTabIndex;
        activeTabIndex = index;

        tabOverviewBtn.getStyleClass().remove("tab-btn-active");
        tabPidBtn.getStyleClass().remove("tab-btn-active");
        tabCliBtn.getStyleClass().remove("tab-btn-active");
        tabBlackboxBtn.getStyleClass().remove("tab-btn-active");
        switch (index) {
            case 0 -> tabOverviewBtn.getStyleClass().add("tab-btn-active");
            case 1 -> tabPidBtn.getStyleClass().add("tab-btn-active");
            case 2 -> tabCliBtn.getStyleClass().add("tab-btn-active");
            default -> tabBlackboxBtn.getStyleClass().add("tab-btn-active");
        }

        Node nextView = switch (index) {
            case 0 -> buildOverviewTab();
            case 1 -> buildPidResultTab();
            case 2 -> buildCliTab();
            default -> new BlackboxTabView(profile, onApplyCalibration, onToast);
        };

        if (!animate || tabViewport.getChildren().isEmpty()) {
            tabViewport.getChildren().setAll(nextView);
            return;
        }
        Node outgoing = tabViewport.getChildren().get(0);
        double exitX = forward ? -24 : 24;
        double enterX = forward ? 24 : -24;
        Animations.slideFadeOut(outgoing, exitX, Duration.millis(120), () -> {
            tabViewport.getChildren().setAll(nextView);
            Animations.slideFadeHorizontal(nextView, enterX, Duration.millis(220));
        });
    }

    private Node buildOverviewTab() {
        VBox container = new VBox(12);
        container.setPadding(new Insets(4, 0, 0, 0));

        // Top 4 physics metric cards (Ixx, Iyy, TWR, Hover %)
        PidResult pid = profile.getCalculatedPid();
        HBox metricsRow = new HBox(10);
        metricsRow.getChildren().addAll(
                createMetricCard("Ixx (ROLL ATALET)", pid != null ? String.format("%.5f", pid.getIxxKgM2()) : "—", "kg·m²"),
                createMetricCard("Iyy (PITCH ATALET)", pid != null ? String.format("%.5f", pid.getIyyKgM2()) : "—", "kg·m²"),
                createMetricCard("TWR (İTKİ/AĞIRLIK)", pid != null ? String.format("%.2f : 1", pid.getTwr()) : "—",
                        pid != null ? String.format("%.0f g maks.", pid.getTotalMaxThrustGrams()) : "hesaplanmadı"),
                createMetricCard("TAHMİNİ HOVER", pid != null ? String.format("%.0f%%", pid.getEstimatedHoverThrottlePercent()) : "—",
                        pid != null ? String.format("ζ = %.2f", pid.getDampingRatioZeta()) : "PID HESAPLA")
        );

        // Split: Blueprint left, specs right
        HBox body = new HBox(18);
        VBox.setVgrow(body, Priority.ALWAYS);

        VBox blueprintBox = new VBox();
        blueprintBox.getStyleClass().add("blueprint-frame");
        blueprintBox.setAlignment(Pos.CENTER);
        blueprintBox.setPadding(new Insets(4));
        HBox.setHgrow(blueprintBox, Priority.ALWAYS);

        CogResult cogResult = CogCalculator.calculate(profile);
        BlueprintCogCanvas canvas = new BlueprintCogCanvas(540, 360);
        canvas.updateState(profile, cogResult);
        blueprintBox.getChildren().add(canvas);

        VBox specs = new VBox(10);
        specs.setMinWidth(260);
        specs.setPrefWidth(272);

        String fwName = profile.getFirmware() != null ? profile.getFirmware().getDisplayName() : "-";
        String batPos = profile.getBatteryPosition() != null
                ? (profile.getBatteryPosition().name().equals("TOP") ? "Üstte (TOP)" : "Altta (BOTTOM)")
                : "-";
        String camInfo = profile.isHasActionCam()
                ? DroneProfile.formatNum(profile.getCamWeightGrams()) + " g"
                : "Yok";

        specs.getChildren().addAll(
                createSpecCard("GEOMETRİ & KÜTLE", new String[][]{
                        {"GÖVDE", profile.getFrameType().getDisplayName()},
                        {"DİYAGONAL", DroneProfile.formatNum(profile.getDiagonalMm()) + " mm"},
                        {"DX / DY", DroneProfile.formatNum(profile.getArmDxMm()) + " / " + DroneProfile.formatNum(profile.getArmDyMm()) + " mm"},
                        {"AUW / MOTOR", DroneProfile.formatNum(profile.getAuwGrams()) + " / " + DroneProfile.formatNum(profile.getMotorWeightGrams()) + " g"},
                        {"KAMERA", camInfo},
                        {"BATARYA YERİ", batPos}
                }),
                createSpecCard("GÜÇ & İTKİ", new String[][]{
                        {"BATARYA", profile.getBatteryCells() + "S · " + profile.getBatteryMah() + " mAh · " + profile.getBatteryC() + "C"},
                        {"BAT. AĞIRLIK", DroneProfile.formatNum(cogResult.batteryWeightGrams()) + " g (" + String.format("%+.1f mm", profile.getBatteryOffsetYMm()) + ")"},
                        {"MOTOR", profile.getMotorStator() + " · " + profile.getMotorKv() + " KV"},
                        {"PERVANE", profile.getPropSummary()}
                }),
                createSpecCard("KONTROLCÜ & CoG", new String[][]{
                        {"YAZILIM", fwName + " · " + profile.getLoopFreqHz() + " Hz"},
                        {"UÇUŞ MODU", profile.getFlightStyle() != null ? profile.getFlightStyle().getDisplayName() : "-"},
                        {"CoG SAPMA", cogResult.offsetText()},
                        {"DENGE", cogResult.status().getLabel()}
                })
        );

        body.getChildren().addAll(blueprintBox, specs);
        container.getChildren().addAll(metricsRow, body);
        return container;
    }

    private Node buildPidResultTab() {
        PidResult pid = profile.getCalculatedPid();
        if (pid == null) {
            return createNotCalculatedPlaceholder();
        }

        VBox container = new VBox(14);
        container.setPadding(new Insets(8, 0, 0, 0));

        // 1. Roll / Pitch / Yaw PID Table
        VBox tableCard = new VBox(8);
        tableCard.getStyleClass().add("panel");
        tableCard.setPadding(new Insets(16, 18, 16, 18));

        HBox tableTop = new HBox(10);
        tableTop.setAlignment(Pos.CENTER_LEFT);
        Label tableTitle = new Label("ROLL / PITCH / YAW PID KAZANÇLARI");
        tableTitle.getStyleClass().add("field-label");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label zetaBadge = new Label(String.format("SÖNÜMLEME ζ = %.2f", pid.getDampingRatioZeta()));
        zetaBadge.getStyleClass().add("title-badge");

        Button drawerBtn = new Button("Gelişmiş Parametreler / Model Verileri");
        drawerBtn.getStyleClass().add("btn-secondary");
        drawerBtn.setStyle("-fx-font-size: 10.5px; -fx-padding: 5 12 5 12;");
        drawerBtn.setFocusTraversable(false);
        drawerBtn.setOnAction(e -> {
            if (onOpenParamsDrawer != null) onOpenParamsDrawer.accept(profile);
        });
        tableTop.getChildren().addAll(tableTitle, sp, zetaBadge, drawerBtn);

        GridPane table = new GridPane();
        String[] cols = {"EKSEN", "P", "I", "D", "D_MIN", "FF"};
        double[] widths = {20, 16, 16, 16, 16, 16};
        for (int c = 0; c < cols.length; c++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(widths[c]);
            cc.setHgrow(Priority.ALWAYS);
            table.getColumnConstraints().add(cc);

            Label h = new Label(cols[c]);
            h.getStyleClass().add("pid-header-cell");
            table.add(h, c, 0);
        }

        addPidRow(table, 1, "ROLL", pid.getpRoll(), pid.getiRoll(), pid.getdRoll(), pid.getdMinRoll(), pid.getFfRoll());
        addPidRow(table, 2, "PITCH", pid.getpPitch(), pid.getiPitch(), pid.getdPitch(), pid.getdMinPitch(), pid.getFfPitch());
        addPidRow(table, 3, "YAW", pid.getpYaw(), pid.getiYaw(), pid.getdYaw(), pid.getdMinYaw(), pid.getFfYaw());

        tableCard.getChildren().addAll(tableTop, table);

        // 2. Low-Pass Filter recommendations (Hz)
        HBox filterRow = new HBox(10);
        filterRow.getChildren().addAll(
                createMetricCard("GYRO LPF 1", pid.getGyroLpf1Hz() + " Hz", "Statik Kesim"),
                createMetricCard("GYRO LPF 2", pid.getGyroLpf2Hz() + " Hz", "Statik Kesim"),
                createMetricCard("D-TERM LPF 1", pid.getDtermLpf1Hz() + " Hz", "Statik Kesim"),
                createMetricCard("D-TERM LPF 2", pid.getDtermLpf2Hz() + " Hz", "Statik Kesim")
        );

        // 3. Technical feedback note card
        VBox noteCard = new VBox(6);
        noteCard.getStyleClass().add("panel");
        noteCard.setPadding(new Insets(12, 16, 12, 16));
        Label noteKicker = new Label("TEKNİK DEĞERLENDİRME & UYARI");
        noteKicker.getStyleClass().add("field-label");
        Label noteText = new Label(pid.getFeedbackNote());
        noteText.getStyleClass().add("page-subtitle");
        noteText.setStyle("-fx-text-fill: #E0E0E0; -fx-font-size: 12px;");
        noteText.setWrapText(true);
        noteCard.getChildren().addAll(noteKicker, noteText);

        // 4. Continuous Handling Profile (FlightFeelPanel)
        FlightFeelPanel feelPanel = new FlightFeelPanel(profile, onApplyFlightFeel);

        // 5. Live 2 kHz Step Response Simulation Panel
        final Axis[] simAxis = {Axis.ROLL};
        final PidResult[] simPid = {pid};

        VBox simCard = new VBox(8);
        simCard.getStyleClass().add("panel");
        simCard.setPadding(new Insets(12, 16, 12, 16));

        HBox simTop = new HBox(8);
        simTop.setAlignment(Pos.CENTER_LEFT);
        Label simTitle = new Label("CANLI STEP RESPONSE SİMÜLASYONU (2 kHz)");
        simTitle.getStyleClass().add("field-label");

        Button rollBtn = new Button("ROLL");
        rollBtn.getStyleClass().addAll("chip-btn", "chip-btn-selected");
        rollBtn.setStyle("-fx-padding: 3 9 3 9; -fx-font-size: 9.5px;");
        rollBtn.setFocusTraversable(false);

        Button pitchBtn = new Button("PITCH");
        pitchBtn.getStyleClass().add("chip-btn");
        pitchBtn.setStyle("-fx-padding: 3 9 3 9; -fx-font-size: 9.5px;");
        pitchBtn.setFocusTraversable(false);

        CheckBox chkP = new CheckBox("P");
        CheckBox chkI = new CheckBox("I");
        CheckBox chkD = new CheckBox("D");
        chkP.setStyle("-fx-font-size: 10px;");
        chkI.setStyle("-fx-font-size: 10px;");
        chkD.setStyle("-fx-font-size: 10px;");

        Region simSp = new Region();
        HBox.setHgrow(simSp, Priority.ALWAYS);

        Label riseBadge = new Label();
        riseBadge.getStyleClass().add("title-badge");
        Label osBadge = new Label();
        osBadge.getStyleClass().add("title-badge");
        Label settleBadge = new Label();
        settleBadge.getStyleClass().add("title-badge");

        simTop.getChildren().addAll(simTitle, rollBtn, pitchBtn, chkP, chkI, chkD, simSp, riseBadge, osBadge, settleBadge);

        VBox simCanvasHolder = new VBox();
        simCanvasHolder.getStyleClass().add("blueprint-frame");
        simCanvasHolder.setAlignment(Pos.CENTER);
        simCanvasHolder.setPadding(new Insets(3));
        StepSimCanvas simCanvas = new StepSimCanvas(780, 185);
        simCanvasHolder.getChildren().add(simCanvas);

        Runnable runSim = () -> {
            SimulationResult res = StepResponseSimulator.simulate(simPid[0], simAxis[0]);
            simCanvas.setResult(res);
            riseBadge.setText(String.format("RISE %.1f ms", res.riseTimeMs()));
            osBadge.setText(String.format("OS %.1f%%", res.overshootPercent()));
            settleBadge.setText(String.format("SETTLE %.0f ms", res.settlingTimeMs()));
        };

        rollBtn.setOnAction(e -> {
            simAxis[0] = Axis.ROLL;
            rollBtn.getStyleClass().add("chip-btn-selected");
            pitchBtn.getStyleClass().remove("chip-btn-selected");
            runSim.run();
        });
        pitchBtn.setOnAction(e -> {
            simAxis[0] = Axis.PITCH;
            pitchBtn.getStyleClass().add("chip-btn-selected");
            rollBtn.getStyleClass().remove("chip-btn-selected");
            runSim.run();
        });
        chkP.selectedProperty().addListener((obs, o, n) -> simCanvas.setComponentVisibility(chkP.isSelected(), chkI.isSelected(), chkD.isSelected()));
        chkI.selectedProperty().addListener((obs, o, n) -> simCanvas.setComponentVisibility(chkP.isSelected(), chkI.isSelected(), chkD.isSelected()));
        chkD.selectedProperty().addListener((obs, o, n) -> simCanvas.setComponentVisibility(chkP.isSelected(), chkI.isSelected(), chkD.isSelected()));

        // Live in-memory preview while dragging Flight Feel sliders!
        feelPanel.setOnPreviewFeel(previewFeel -> {
            DroneProfile temp = profile.copy();
            temp.setFlightFeel(previewFeel);
            simPid[0] = PidOptimizer.optimize(temp);
            runSim.run();
        });

        runSim.run();
        simCard.getChildren().addAll(simTop, simCanvasHolder);

        container.getChildren().addAll(feelPanel, simCard, tableCard, filterRow, noteCard);

        ScrollPane scroll = new ScrollPane(container);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        return scroll;
    }

    private Node buildCliTab() {
        PidResult pid = profile.getCalculatedPid();
        if (pid == null) {
            return createNotCalculatedPlaceholder();
        }
        return new CliFlashTabView(profile, pid, onSaveDiff, onConfirmFlash, onToast);
    }

    private VBox createNotCalculatedPlaceholder() {
        VBox box = new VBox(12);
        box.getStyleClass().add("empty-state-box");
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(48));

        Label title = new Label("Henüz PID hesaplanmadı");
        title.getStyleClass().add("page-title");
        title.setStyle("-fx-font-size: 16px;");

        Label sub = new Label("Atalet momenti (Ixx/Iyy), TWR, optimum PID kazançları ve Betaflight CLI çıktısı için hesaplamayı başlatın.");
        sub.getStyleClass().add("page-subtitle");

        Button btn = new Button("PID HESAPLA");
        btn.getStyleClass().add("btn-primary");
        btn.setFocusTraversable(false);
        btn.setOnAction(e -> this.onCalculatePid.accept(profile));

        box.getChildren().addAll(title, sub, btn);
        return box;
    }

    private void addPidRow(GridPane table, int rowIdx, String axis, int p, int i, int d, int dMin, int ff) {
        String[] vals = {axis, String.valueOf(p), String.valueOf(i), String.valueOf(d), String.valueOf(dMin), String.valueOf(ff)};
        for (int c = 0; c < vals.length; c++) {
            Label cell = new Label(vals[c]);
            cell.getStyleClass().add(c == 0 ? "pid-axis-cell" : "pid-value-cell");
            cell.getStyleClass().add("pid-row-border");
            cell.setMaxWidth(Double.MAX_VALUE);
            table.add(cell, c, rowIdx);
        }
    }

    private VBox createMetricCard(String labelText, String valueText, String subText) {
        VBox card = new VBox(3);
        card.getStyleClass().add("metric-card");
        HBox.setHgrow(card, Priority.ALWAYS);
        card.setMaxWidth(Double.MAX_VALUE);

        Label lbl = new Label(labelText);
        lbl.getStyleClass().add("field-label");
        lbl.setStyle("-fx-font-size: 9px;");

        Label val = new Label(valueText);
        val.getStyleClass().add("metric-value");

        Label sub = new Label(subText);
        sub.getStyleClass().add("mono-muted");
        sub.setStyle("-fx-font-size: 9.5px;");

        card.getChildren().addAll(lbl, val, sub);
        return card;
    }

    private VBox createSpecCard(String sectionTitle, String[][] rows) {
        VBox card = new VBox(6);
        card.getStyleClass().add("panel");
        card.setPadding(new Insets(10, 12, 10, 12));

        Label title = new Label(sectionTitle);
        title.getStyleClass().add("field-label");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(4);

        for (int i = 0; i < rows.length; i++) {
            Label k = new Label(rows[i][0]);
            k.getStyleClass().add("mono-muted");
            k.setStyle("-fx-font-size: 9.5px;");

            Label v = new Label(rows[i][1]);
            v.getStyleClass().add("mono-value");
            v.setStyle("-fx-font-size: 10.5px;");

            Region filler = new Region();
            GridPane.setHgrow(filler, Priority.ALWAYS);

            grid.add(k, 0, i);
            grid.add(filler, 1, i);
            grid.add(v, 2, i);
        }

        card.getChildren().addAll(title, grid);
        return card;
    }
}
