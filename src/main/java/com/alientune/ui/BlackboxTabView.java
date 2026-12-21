package com.alientune.ui;

import com.alientune.engine.BlackboxCsvParser;
import com.alientune.engine.BlackboxData;
import com.alientune.engine.BlackboxPidCalibrator;
import com.alientune.engine.BlackboxPidCalibrator.CalibrationResult;
import com.alientune.engine.FftAnalyzer;
import com.alientune.engine.FftAnalyzer.FftResult;
import com.alientune.engine.StepResponseAnalyzer;
import com.alientune.engine.StepResponseAnalyzer.StepResult;
import com.alientune.engine.SystemIdentifier;
import com.alientune.engine.SystemIdentifier.SystemIdResult;
import com.alientune.engine.PidOptimizer;
import com.alientune.model.DroneProfile;
import com.alientune.model.PidResult;
import com.alientune.ui.BlackboxCharts.FftSpectrumCanvas;
import com.alientune.ui.BlackboxCharts.StepResponseCanvas;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * "Blackbox & FFT" tab view supporting drag-and-drop / FileChooser CSV loading,
 * background Task parsing & FFT analysis, blueprint charts, and PID Delta calibration.
 */
public class BlackboxTabView extends ScrollPane {

    private record AnalysisBundle(
            BlackboxData data,
            FftResult fft,
            StepResult step,
            SystemIdResult sysId,
            CalibrationResult calibration
    ) {}

    private final DroneProfile profile;
    private final BiConsumer<PidResult, String> onApplyCalibration;
    private final Consumer<String> onToast;

    private final VBox content;
    private final ProgressBar progressBar;
    private final Label statusLabel;
    private final FftSpectrumCanvas fftCanvas;
    private final StepResponseCanvas stepCanvas;
    private final VBox resultsContainer;
    private final VBox comparisonBox;
    private final VBox rationaleBox;
    private final Button applyBtn;

    private AnalysisBundle lastBundle;

    public BlackboxTabView(DroneProfile profile,
                           BiConsumer<PidResult, String> onApplyCalibration,
                           Consumer<String> onToast) {
        this.profile = profile;
        this.onApplyCalibration = onApplyCalibration;
        this.onToast = onToast;

        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        setVbarPolicy(ScrollBarPolicy.AS_NEEDED);

        content = new VBox(12);
        content.setPadding(new Insets(8, 2, 16, 0));

        // 1. Drag-and-drop CSV Upload Box
        VBox dropZone = new VBox(8);
        dropZone.getStyleClass().add("drop-zone");
        dropZone.setAlignment(Pos.CENTER);
        dropZone.setPadding(new Insets(16, 20, 16, 20));

        Label dropTitle = new Label("Betaflight Blackbox CSV Dosyasını Buraya Sürükleyin");
        dropTitle.getStyleClass().add("card-title");

        String prevPath = profile.getLastBlackboxPath();
        Label dropSub = new Label(prevPath != null && !prevPath.isBlank()
                ? "Son analiz: " + Path.of(prevPath).getFileName()
                : "time, gyroADC[0..2], setpoint[0..2] / rcCommand[0..2] sütunları desteklenir.");
        dropSub.getStyleClass().add("mono-muted");
        dropSub.setStyle("-fx-font-size: 10px;");

        Button pickBtn = new Button("Dosya Seç (.csv)");
        pickBtn.getStyleClass().add("btn-secondary");
        pickBtn.setFocusTraversable(false);
        pickBtn.setOnAction(e -> openFileChooser());

        dropZone.getChildren().addAll(dropTitle, dropSub, pickBtn);

        // Drag & drop handlers
        dropZone.setOnDragOver(e -> {
            Dragboard db = e.getDragboard();
            if (db.hasFiles() && db.getFiles().get(0).getName().toLowerCase().endsWith(".csv")) {
                e.acceptTransferModes(TransferMode.COPY);
                if (!dropZone.getStyleClass().contains("drop-zone-hover")) {
                    dropZone.getStyleClass().add("drop-zone-hover");
                }
            }
            e.consume();
        });
        dropZone.setOnDragExited(e -> {
            dropZone.getStyleClass().remove("drop-zone-hover");
            e.consume();
        });
        dropZone.setOnDragDropped(e -> {
            dropZone.getStyleClass().remove("drop-zone-hover");
            Dragboard db = e.getDragboard();
            boolean ok = false;
            if (db.hasFiles()) {
                File f = db.getFiles().get(0);
                if (f.getName().toLowerCase().endsWith(".csv")) {
                    startAnalysis(f.toPath());
                    ok = true;
                }
            }
            e.setDropCompleted(ok);
            e.consume();
        });

        // 2. Minimalist Progress Bar
        HBox progressRow = new HBox(12);
        progressRow.setAlignment(Pos.CENTER_LEFT);
        progressBar = new ProgressBar(0);
        progressBar.getStyleClass().add("dark-progress");
        progressBar.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(progressBar, Priority.ALWAYS);
        progressBar.setVisible(false);
        progressBar.setManaged(false);

        statusLabel = new Label("Hazır — CSV dosyası bekleniyor.");
        statusLabel.getStyleClass().add("mono-muted");
        statusLabel.setStyle("-fx-font-size: 10px;");
        progressRow.getChildren().addAll(progressBar, statusLabel);

        // 3. Charts Row (FFT Spectrum + Step Response)
        HBox chartsRow = new HBox(12);
        VBox fftCard = new VBox(fftCanvas = new FftSpectrumCanvas(400, 210));
        fftCard.getStyleClass().add("blueprint-frame");
        fftCard.setPadding(new Insets(4));
        fftCard.setAlignment(Pos.CENTER);
        HBox.setHgrow(fftCard, Priority.ALWAYS);

        VBox stepCard = new VBox(stepCanvas = new StepResponseCanvas(400, 210));
        stepCard.getStyleClass().add("blueprint-frame");
        stepCard.setPadding(new Insets(4));
        stepCard.setAlignment(Pos.CENTER);
        HBox.setHgrow(stepCard, Priority.ALWAYS);

        chartsRow.getChildren().addAll(fftCard, stepCard);

        // 4. Calibration Comparison & Apply Panel (shown after analysis finishes)
        resultsContainer = new VBox(12);
        resultsContainer.setVisible(false);
        resultsContainer.setManaged(false);

        comparisonBox = new VBox(8);
        comparisonBox.getStyleClass().add("panel");
        comparisonBox.setPadding(new Insets(14, 16, 14, 16));

        rationaleBox = new VBox(6);
        rationaleBox.getStyleClass().add("panel");
        rationaleBox.setPadding(new Insets(12, 16, 12, 16));

        HBox applyRow = new HBox();
        applyRow.setAlignment(Pos.CENTER_RIGHT);
        applyBtn = new Button("Yeni Ayarı Profile Uygula");
        applyBtn.getStyleClass().add("btn-primary");
        applyBtn.setFocusTraversable(false);
        applyBtn.setOnAction(e -> {
            if (lastBundle != null) {
                if (lastBundle.sysId() != null && lastBundle.sysId().valid()) {
                    profile.getSystemIdParams().put(PidOptimizer.KEY_K_PLANT, lastBundle.sysId().estimatedKPlant());
                    profile.getSystemIdParams().put(PidOptimizer.KEY_TAU_MOTOR, lastBundle.sysId().estimatedMotorTimeConstMs());
                }
                onApplyCalibration.accept(
                        lastBundle.calibration().calibratedPid(),
                        lastBundle.data().sourcePath()
                );
            }
        });
        applyRow.getChildren().add(applyBtn);

        resultsContainer.getChildren().addAll(comparisonBox, rationaleBox, applyRow);

        content.getChildren().addAll(dropZone, progressRow, chartsRow, resultsContainer);
        setContent(content);
    }

    private void openFileChooser() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Betaflight Blackbox CSV Dosyası Seç");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Blackbox CSV (*.csv)", "*.csv")
        );
        if (getScene() != null && getScene().getWindow() != null) {
            File file = chooser.showOpenDialog(getScene().getWindow());
            if (file != null) {
                startAnalysis(file.toPath());
            }
        }
    }

    private void startAnalysis(Path csvPath) {
        progressBar.setVisible(true);
        progressBar.setManaged(true);
        statusLabel.setText("Okunuyor ve FFT hesaplanıyor: " + csvPath.getFileName());

        Task<AnalysisBundle> task = new Task<>() {
            @Override
            protected AnalysisBundle call() throws Exception {
                updateProgress(0.05, 1.0);
                BlackboxData data = BlackboxCsvParser.parse(csvPath, p -> updateProgress(p, 1.0));
                updateProgress(0.75, 1.0);
                FftResult fft = FftAnalyzer.analyze(data);
                updateProgress(0.88, 1.0);
                StepResult step = StepResponseAnalyzer.analyze(data);
                updateProgress(0.92, 1.0);
                SystemIdResult sysId = SystemIdentifier.identify(data);
                updateProgress(0.96, 1.0);
                CalibrationResult cal = BlackboxPidCalibrator.calibrate(profile, fft, step);
                updateProgress(1.0, 1.0);
                return new AnalysisBundle(data, fft, step, sysId, cal);
            }
        };

        progressBar.progressProperty().bind(task.progressProperty());

        task.setOnSucceeded(e -> {
            progressBar.progressProperty().unbind();
            progressBar.setVisible(false);
            progressBar.setManaged(false);
            lastBundle = task.getValue();
            renderResults(lastBundle);
        });

        task.setOnFailed(e -> {
            progressBar.progressProperty().unbind();
            progressBar.setVisible(false);
            progressBar.setManaged(false);
            String msg = task.getException() != null ? task.getException().getMessage() : "Bilinmeyen hata";
            statusLabel.setText("Analiz hatası: " + msg);
            if (onToast != null) onToast.accept("CSV Analiz Hatası: " + msg);
        });

        Thread worker = new Thread(task, "alientune-blackbox-worker");
        worker.setDaemon(true);
        worker.start();
    }

    private void renderResults(AnalysisBundle bundle) {
        BlackboxData d = bundle.data();
        FftResult fft = bundle.fft();
        StepResult step = bundle.step();
        CalibrationResult cal = bundle.calibration();

        statusLabel.setText(String.format(
                "%d örnek · %.0f Hz · %.1f sn  |  Roll Peak %.0f Hz · Pitch Peak %.0f Hz  |  Gürültü %.0f/100",
                d.totalSamples(), d.sampleRateHz(), d.durationSeconds(),
                fft.rollPeakHz(), fft.pitchPeakHz(), fft.noiseScore()
        ));

        fftCanvas.setResult(fft);
        stepCanvas.setResult(step);

        // Build comparison table (Previous vs Calibrated)
        comparisonBox.getChildren().clear();
        HBox top = new HBox(8);
        top.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("KALİBRE EDİLMİŞ PID ÖNERİSİ (ÖNCEKİ → YENİ)");
        title.getStyleClass().add("field-label");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        String osText = step.hasRealSteps()
                ? String.format("R OS: %.1f%% · %.0fms  |  P OS: %.1f%% · %.0fms",
                        step.roll().overshootPercent(), step.roll().riseTimeMs(),
                        step.pitch().overshootPercent(), step.pitch().riseTimeMs())
                : "STEP YOK";
        Label badge = new Label(osText);
        badge.getStyleClass().add("title-badge");
        top.getChildren().addAll(title, sp, badge);

        PidResult prev = cal.previousPid();
        PidResult next = cal.calibratedPid();

        GridPane grid = new GridPane();
        String[] cols = {"EKSEN", "P", "I", "D", "D_MIN", "FF"};
        double[] widths = {20, 16, 16, 16, 16, 16};
        for (int c = 0; c < cols.length; c++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(widths[c]);
            cc.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(cc);
            Label h = new Label(cols[c]);
            h.getStyleClass().add("pid-header-cell");
            grid.add(h, c, 0);
        }

        addDeltaRow(grid, 1, "ROLL",
                prev.getpRoll(), next.getpRoll(),
                prev.getiRoll(), next.getiRoll(),
                prev.getdRoll(), next.getdRoll(),
                prev.getdMinRoll(), next.getdMinRoll(),
                prev.getFfRoll(), next.getFfRoll());
        addDeltaRow(grid, 2, "PITCH",
                prev.getpPitch(), next.getpPitch(),
                prev.getiPitch(), next.getiPitch(),
                prev.getdPitch(), next.getdPitch(),
                prev.getdMinPitch(), next.getdMinPitch(),
                prev.getFfPitch(), next.getFfPitch());
        addDeltaRow(grid, 3, "FİLTRE",
                prev.getGyroLpf1Hz(), next.getGyroLpf1Hz(),
                prev.getGyroLpf2Hz(), next.getGyroLpf2Hz(),
                prev.getDtermLpf1Hz(), next.getDtermLpf1Hz(),
                prev.getDtermLpf2Hz(), next.getDtermLpf2Hz(),
                fft.recommendedNotchHz(), fft.recommendedNotchHz());

        Label filterLegend = new Label("FİLTRE satırı: Gyro LPF1 | Gyro LPF2 | D-term LPF1 | D-term LPF2 | Önerilen Notch (Hz)");
        filterLegend.getStyleClass().add("mono-muted");
        filterLegend.setStyle("-fx-font-size: 9.5px;");

        comparisonBox.getChildren().addAll(top, grid, filterLegend);

        // Rationale list
        rationaleBox.getChildren().clear();
        Label rTitle = new Label("KALİBRASYON GEREKÇELERİ");
        rTitle.getStyleClass().add("field-label");
        rationaleBox.getChildren().add(rTitle);
        if (bundle.sysId() != null) {
            Label sysLbl = new Label("• " + bundle.sysId().summary());
            sysLbl.getStyleClass().add("page-subtitle");
            sysLbl.setStyle(bundle.sysId().valid()
                    ? "-fx-text-fill: #F0F0F0; -fx-font-size: 11.5px; -fx-font-weight: 700;"
                    : "-fx-text-fill: #8A8A8A; -fx-font-size: 11px;");
            sysLbl.setWrapText(true);
            rationaleBox.getChildren().add(sysLbl);
        }
        for (String line : cal.rationales()) {
            Label l = new Label("• " + line);
            l.getStyleClass().add("page-subtitle");
            l.setStyle("-fx-text-fill: #E0E0E0; -fx-font-size: 11.5px;");
            l.setWrapText(true);
            rationaleBox.getChildren().add(l);
        }

        resultsContainer.setVisible(true);
        resultsContainer.setManaged(true);
        Animations.fadeSlideIn(resultsContainer, 12, Duration.millis(260), Duration.ZERO);
    }

    private void addDeltaRow(GridPane grid, int row, String label,
                             int p0, int p1, int i0, int i1,
                             int d0, int d1, int dm0, int dm1,
                             int f0, int f1) {
        Label axis = new Label(label);
        axis.getStyleClass().addAll("pid-axis-cell", "pid-row-border");
        axis.setMaxWidth(Double.MAX_VALUE);
        grid.add(axis, 0, row);

        int[][] pairs = {{p0, p1}, {i0, i1}, {d0, d1}, {dm0, dm1}, {f0, f1}};
        for (int c = 0; c < pairs.length; c++) {
            int oldV = pairs[c][0];
            int newV = pairs[c][1];
            String text = oldV == newV ? String.valueOf(newV) : oldV + " → " + newV;
            Label cell = new Label(text);
            cell.getStyleClass().addAll("pid-row-border", "mono-value");
            cell.setPadding(new Insets(9, 12, 9, 12));
            cell.setMaxWidth(Double.MAX_VALUE);
            cell.setStyle(oldV == newV
                    ? "-fx-font-size: 12px; -fx-text-fill: #9A9A9A;"
                    : "-fx-font-size: 12px; -fx-font-weight: 700; -fx-text-fill: #FFFFFF;");
            grid.add(cell, c + 1, row);
        }
    }
}
