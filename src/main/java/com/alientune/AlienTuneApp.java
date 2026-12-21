package com.alientune;

import com.alientune.engine.PidOptimizer;
import com.alientune.model.DroneProfile;
import com.alientune.model.FcBackupSnapshot;
import com.alientune.model.FlightFeelProfile;
import com.alientune.model.PidResult;
import com.alientune.service.BackupService;
import com.alientune.service.HangarService;
import com.alientune.service.SerialFcService;
import com.alientune.service.SerialFcService.PortInfo;
import com.alientune.service.SerialFcService.VerifyResult;
import com.alientune.ui.Animations;
import com.alientune.ui.DashboardView;
import com.alientune.ui.DriverToolsView;
import com.alientune.ui.ExtendedParamsDrawer;
import com.alientune.ui.HangarSidebar;
import com.alientune.ui.TitleBar;
import com.alientune.ui.WizardView;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.io.File;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * AlienTune — Minimalist Blueprint FPV Drone Tuning Desktop UI (Stage 2).
 * Integrates Jackson JSON persistence via HangarService while preserving the
 * frameless dark window, blueprint aesthetic, and smooth Fade+Slide animations.
 */
public class AlienTuneApp extends Application {
    private static final double WINDOW_WIDTH = 1140;
    private static final double WINDOW_HEIGHT = 700;

    private final HangarService hangarService = new HangarService();
    private final BackupService backupService = new BackupService();
    private final SerialFcService serialService = new SerialFcService();
    private final ObservableList<DroneProfile> hangarProfiles = FXCollections.observableArrayList();
    private DroneProfile activeProfile;
    private HangarSidebar sidebar;
    private StackPane contentHost;
    private StackPane overlayHost;
    private BorderPane shell;
    private Stage primaryStage;

    private boolean fcConnected = false;
    private String fcConnectedPort = null;
    private String fcStatusText = "BAĞLI DEĞİL";
    private int currentDashboardTab = 0;

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        stage.initStyle(StageStyle.UNDECORATED);
        stage.setTitle("AlienTune");

        // Load real persisted profiles from hangar/*.json
        hangarProfiles.setAll(hangarService.loadAllProfiles());
        activeProfile = hangarProfiles.isEmpty() ? null : hangarProfiles.get(0);

        shell = new BorderPane();
        shell.getStyleClass().add("app-shell");

        TitleBar titleBar = new TitleBar(stage, () ->
                Animations.fadeOutAndRun(shell, Duration.millis(170), Platform::exit)
        );
        shell.setTop(titleBar);

        sidebar = new HangarSidebar(
                this::openProfile,
                this::openCreateWizard,
                this::openDriverTools,
                this::handleExportBackup,
                this::handleImportBackup
        );
        shell.setLeft(sidebar);

        contentHost = new StackPane();
        contentHost.setAlignment(Pos.TOP_LEFT);

        overlayHost = new StackPane(contentHost);
        shell.setCenter(overlayHost);

        sidebar.setProfiles(hangarProfiles, activeProfile, false);
        if (activeProfile != null) {
            showView(createDashboard(activeProfile, 0), false);
        } else {
            showView(createEmptyHangarView(), false);
        }

        Scene scene = new Scene(shell, WINDOW_WIDTH, WINDOW_HEIGHT);
        scene.setFill(Color.web("#0A0A0A"));
        String css = Objects.requireNonNull(
                getClass().getResource("/com/alientune/styles.css"),
                "styles.css not found"
        ).toExternalForm();
        scene.getStylesheets().add(css);

        stage.setScene(scene);
        stage.centerOnScreen();

        // Smooth launch animation
        stage.setOpacity(0.0);
        shell.setOpacity(0.0);
        shell.setTranslateY(16);
        stage.show();

        javafx.animation.Timeline stageFade = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(
                        Duration.millis(280),
                        new javafx.animation.KeyValue(stage.opacityProperty(), 1.0, Animations.EASE_OUT)
                )
        );
        stageFade.play();
        Animations.fadeSlideIn(shell, 16, Duration.millis(360), Duration.millis(40));
    }

    private DashboardView createDashboard(DroneProfile profile, int initialTab) {
        this.currentDashboardTab = initialTab;
        return new DashboardView(
                profile,
                this::openEditWizard,
                this::confirmDelete,
                this::calculateAndPersistPid,
                (calibratedPid, blackboxPath) -> applyBlackboxCalibration(profile, calibratedPid, blackboxPath),
                this::openExtendedParamsDrawer,
                diff -> saveProfileDiff(profile, diff),
                this::confirmFlashModal,
                feel -> applyFlightFeel(profile, feel),
                fcStatusText,
                fcConnected,
                this::scanAndVerifyFcInBackground,
                this::readSnapshotFromConnectedFc,
                msg -> showToast(msg, false),
                initialTab
        );
    }

    private void scanAndVerifyFcInBackground() {
        showToast("USB / COM portları taranıyor...", false);
        Task<VerifyResult> task = new Task<>() {
            @Override
            protected VerifyResult call() {
                List<PortInfo> ports = serialService.listPorts();
                for (PortInfo port : ports) {
                    VerifyResult res = serialService.connectAndVerify(port.systemPortName(), "Betaflight", null);
                    if (res.verified()) {
                        fcConnectedPort = port.systemPortName();
                        return res;
                    }
                }
                fcConnectedPort = null;
                return new VerifyResult(false, "", "Bağlı doğrulanmış FC bulunamadı");
            }
        };
        task.setOnSucceeded(e -> {
            VerifyResult res = task.getValue();
            fcConnected = res.verified();
            fcStatusText = res.verified() ? compactFirmwareLabel(res.firmwareLine()) : "BAĞLI DEĞİL";
            if (activeProfile != null) {
                showView(createDashboard(activeProfile, currentDashboardTab), false);
            }
            showToast(fcConnected ? "FC bağlı: " + fcStatusText : "Bağlı uçuş kontrolcüsü bulunamadı.", !fcConnected);
        });
        task.setOnFailed(e -> {
            fcConnected = false;
            fcConnectedPort = null;
            fcStatusText = "BAĞLI DEĞİL";
            showToast("FC tarama hatası.", true);
        });
        Thread th = new Thread(task, "alientune-fc-probe");
        th.setDaemon(true);
        th.start();
    }

    private void readSnapshotFromConnectedFc(DroneProfile profile) {
        if (!fcConnected || fcConnectedPort == null) {
            showToast("Önce bir FC bağlayın veya sol kırmızı rozete tıklayıp tarayın.", true);
            return;
        }
        showToast("Karttan ayarlar okunuyor (" + fcConnectedPort + ")...", false);
        Task<FcBackupSnapshot> task = new Task<>() {
            @Override
            protected FcBackupSnapshot call() {
                FcBackupSnapshot snap = serialService.readFullSnapshot(fcConnectedPort, null);
                hangarService.saveBackupSnapshot(profile.getName(), snap);
                return snap;
            }
        };
        task.setOnSucceeded(e -> {
            FcBackupSnapshot snap = task.getValue();
            profile.setInitialBackup(snap);
            profile.setLastDiffText(snap.getRawDiff());
            hangarService.saveProfile(profile);
            fcStatusText = compactFirmwareLabel(snap.getFirmwareVersion());
            hangarProfiles.setAll(hangarService.loadAllProfiles());
            activeProfile = hangarProfiles.stream()
                    .filter(p -> p.getId().equals(profile.getId()))
                    .findFirst().orElse(profile);
            sidebar.setProfiles(hangarProfiles, activeProfile, false);
            showView(createDashboard(activeProfile, 2), true);
            showToast("Kart okundu ve yedeklendi (" + snap.getParsedSettings().size() + " ayar).", false);
        });
        task.setOnFailed(e -> {
            String msg = task.getException() != null ? task.getException().getMessage() : "Okuma hatası";
            showToast("Karttan okuma başarısız: " + msg, true);
        });
        Thread th = new Thread(task, "alientune-fc-read");
        th.setDaemon(true);
        th.start();
    }

    private String compactFirmwareLabel(String rawLine) {
        if (rawLine == null || rawLine.isBlank()) return "Betaflight";
        String clean = rawLine.replaceFirst("^#\\s*", "").trim();
        // Format e.g. "Betaflight / STM32F405 (S405) 4.5.1 Jun 1 2024" -> "Betaflight 4.5.1 • STM32F405"
        String[] parts = clean.split("\\s+");
        String fw = parts.length > 0 ? parts[0] : "Betaflight";
        String target = "";
        String ver = "";
        for (String p : parts) {
            if (p.matches("(?i)STM32[A-Z0-9]+")) target = p;
            if (p.matches("\\d+\\.\\d+(\\.\\d+)?")) ver = p;
        }
        String label = fw + (ver.isEmpty() ? "" : " " + ver);
        if (!target.isEmpty()) label += " • " + target;
        return label.length() > 30 ? label.substring(0, 30) : label;
    }

    private void handleExportBackup() {
        if (activeProfile == null) {
            showToast("Yedeklemek için önce Hangar'dan bir profil seçin.", true);
            return;
        }
        if (fcConnected && fcConnectedPort != null) {
            showChoiceModal(
                    "YEDEKLE // CANLI FC ALGILANDI",
                    "Karttaki güncel ayarlar da okunup yedeğe eklensin mi?",
                    "Evet, karttan oku ve yedekle seçilirse önce güncel diff all okunup pakete dahil edilir.",
                    "Sadece Profili Yedekle",
                    "Karttan Oku ve Yedekle",
                    () -> doExportWithChooser(activeProfile),
                    () -> {
                        Task<FcBackupSnapshot> t = new Task<>() {
                            @Override
                            protected FcBackupSnapshot call() {
                                return serialService.readFullSnapshot(fcConnectedPort, null);
                            }
                        };
                        t.setOnSucceeded(ev -> {
                            activeProfile.setInitialBackup(t.getValue());
                            activeProfile.setLastDiffText(t.getValue().getRawDiff());
                            hangarService.saveProfile(activeProfile);
                            doExportWithChooser(activeProfile);
                        });
                        t.setOnFailed(ev -> doExportWithChooser(activeProfile));
                        Thread th = new Thread(t, "alientune-export-read");
                        th.setDaemon(true);
                        th.start();
                    }
            );
        } else {
            doExportWithChooser(activeProfile);
        }
    }

    private void doExportWithChooser(DroneProfile profile) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("AlienTune Yedek Paketi Kaydet");
        chooser.setInitialFileName(BackupService.suggestFileName(profile));
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("AlienTune Yedek (*.alientune.json)", "*.alientune.json"),
                new FileChooser.ExtensionFilter("JSON Dosyası (*.json)", "*.json")
        );
        File target = chooser.showSaveDialog(primaryStage);
        if (target == null) return;
        try {
            backupService.exportProfile(profile, target);
            showToast("Yedek kaydedildi: " + target.getName(), false);
        } catch (Exception ex) {
            showToast("Yedekleme hatası: " + ex.getMessage(), true);
        }
    }

    private void handleImportBackup() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("AlienTune Yedek Dosyası Aç");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("AlienTune / JSON Yedek", "*.alientune.json", "*.json")
        );
        File source = chooser.showOpenDialog(primaryStage);
        if (source == null) return;

        DroneProfile imported;
        try {
            imported = backupService.importProfile(source);
        } catch (Exception ex) {
            showToast("Yedek okunamadı: " + ex.getMessage(), true);
            return;
        }

        if (activeProfile != null) {
            showChoiceModal(
                    "YEDEKTEN YÜKLE // İÇE AKTARMA",
                    imported.getName() + " nasıl içe aktarılsın?",
                    "Mevcut seçili profili (" + activeProfile.getName() + ") güncelleyebilir veya yeni bir profil olarak Hangar'a ekleyebilirsiniz.",
                    "Yeni Profil Olarak Ekle",
                    "Mevcut Profili Güncelle",
                    () -> {
                        imported.setId(UUID.randomUUID().toString());
                        persistAndShow(imported, "Yedek yeni profil olarak eklendi: " + imported.getName());
                    },
                    () -> {
                        imported.setId(activeProfile.getId());
                        persistAndShow(imported, "Profil yedekten güncellendi: " + imported.getName());
                    }
            );
        } else {
            persistAndShow(imported, "Yedek Hangar'a eklendi: " + imported.getName());
        }
    }

    private void showChoiceModal(String kickerText, String titleText, String descText,
                                 String secondaryBtnText, String primaryBtnText,
                                 Runnable onSecondary, Runnable onPrimary) {
        StackPane backdrop = new StackPane();
        backdrop.getStyleClass().add("modal-backdrop");
        backdrop.setAlignment(Pos.CENTER);

        VBox card = new VBox(14);
        card.getStyleClass().add("modal-card");
        card.setMaxWidth(450);
        card.setMaxHeight(Region.USE_PREF_SIZE);

        Label kicker = new Label(kickerText);
        kicker.getStyleClass().add("page-kicker");
        Label title = new Label(titleText);
        title.getStyleClass().add("page-title");
        title.setStyle("-fx-font-size: 16px;");
        title.setWrapText(true);
        Label desc = new Label(descText);
        desc.getStyleClass().add("page-subtitle");
        desc.setWrapText(true);

        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_RIGHT);

        Button cancelBtn = new Button("İptal");
        cancelBtn.getStyleClass().add("btn-secondary");
        cancelBtn.setFocusTraversable(false);

        Button secBtn = new Button(secondaryBtnText);
        secBtn.getStyleClass().add("btn-secondary");
        secBtn.setFocusTraversable(false);

        Button priBtn = new Button(primaryBtnText);
        priBtn.getStyleClass().add("btn-primary");
        priBtn.setFocusTraversable(false);

        actions.getChildren().addAll(cancelBtn, secBtn, priBtn);
        card.getChildren().addAll(kicker, title, desc, actions);
        backdrop.getChildren().add(card);

        Runnable closeModal = () -> Animations.fadeOutAndRun(backdrop, Duration.millis(150),
                () -> overlayHost.getChildren().remove(backdrop));

        cancelBtn.setOnAction(e -> closeModal.run());
        backdrop.setOnMouseClicked(e -> {
            if (e.getTarget() == backdrop) closeModal.run();
        });
        secBtn.setOnAction(e -> {
            closeModal.run();
            if (onSecondary != null) onSecondary.run();
        });
        priBtn.setOnAction(e -> {
            closeModal.run();
            if (onPrimary != null) onPrimary.run();
        });

        overlayHost.getChildren().add(backdrop);
        Animations.fadeSlideIn(backdrop, 0, Duration.millis(180), Duration.ZERO);
        Animations.fadeSlideIn(card, 12, Duration.millis(220), Duration.ZERO);
    }

    private void applyFlightFeel(DroneProfile profile, FlightFeelProfile feel) {
        profile.setFlightFeel(feel);
        calculateAndPersistPid(profile);
    }

    private void saveProfileDiff(DroneProfile profile, String diffText) {
        try {
            profile.setLastDiffText(diffText);
            hangarService.saveProfile(profile);
        } catch (Exception ex) {
            showToast("Diff kaydedilemedi: " + ex.getMessage(), true);
        }
    }

    private void openDriverTools() {
        sidebar.setProfiles(hangarProfiles, null, true);
        showView(new DriverToolsView(msg -> showToast(msg, false)), true);
    }

    private void confirmFlashModal(Runnable onConfirmed) {
        StackPane backdrop = new StackPane();
        backdrop.getStyleClass().add("modal-backdrop");
        backdrop.setAlignment(Pos.CENTER);

        VBox card = new VBox(14);
        card.getStyleClass().add("modal-card");
        card.setMaxWidth(420);
        card.setMaxHeight(Region.USE_PREF_SIZE);

        Label kicker = new Label("GÜVENLİK DOĞRULAMASI // FC YAZMA");
        kicker.getStyleClass().add("page-kicker");

        Label title = new Label("Pervanelerin çıkarıldığından emin misiniz?");
        title.getStyleClass().add("page-title");
        title.setStyle("-fx-font-size: 16px;");
        title.setWrapText(true);

        Label desc = new Label("Ayarlar karta yazılıp 'save' komutu gönderilecek ve uçuş kontrolcüsü yeniden başlatılacaktır.");
        desc.getStyleClass().add("page-subtitle");
        desc.setWrapText(true);

        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_RIGHT);

        Button cancelBtn = new Button("Vazgeç");
        cancelBtn.getStyleClass().add("btn-secondary");
        cancelBtn.setFocusTraversable(false);

        Button confirmBtn = new Button("Evet, Karta Yaz");
        confirmBtn.getStyleClass().add("btn-primary");
        confirmBtn.setFocusTraversable(false);

        actions.getChildren().addAll(cancelBtn, confirmBtn);
        card.getChildren().addAll(kicker, title, desc, actions);
        backdrop.getChildren().add(card);

        Runnable closeModal = () -> Animations.fadeOutAndRun(backdrop, Duration.millis(150),
                () -> overlayHost.getChildren().remove(backdrop));

        cancelBtn.setOnAction(e -> closeModal.run());
        backdrop.setOnMouseClicked(e -> {
            if (e.getTarget() == backdrop) closeModal.run();
        });
        confirmBtn.setOnAction(e -> {
            closeModal.run();
            if (onConfirmed != null) onConfirmed.run();
        });

        overlayHost.getChildren().add(backdrop);
        Animations.fadeSlideIn(backdrop, 0, Duration.millis(180), Duration.ZERO);
        Animations.fadeSlideIn(card, 12, Duration.millis(220), Duration.ZERO);
    }

    private void openExtendedParamsDrawer(DroneProfile profile) {
        PidResult current = profile.getCalculatedPid() != null
                ? profile.getCalculatedPid()
                : PidOptimizer.optimize(profile);
        if (current.getParameters().isEmpty()) {
            current = PidOptimizer.optimize(profile);
        }

        final ExtendedParamsDrawer[] holder = new ExtendedParamsDrawer[1];
        ExtendedParamsDrawer drawer = new ExtendedParamsDrawer(
                current.getParameters(),
                overrides -> {
                    profile.getParameterOverrides().clear();
                    profile.getParameterOverrides().putAll(overrides);
                    calculateAndPersistPid(profile);
                    showToast("Parametre override kaydedildi ve PID yeniden hesaplandı.", false);
                },
                () -> {
                    profile.getParameterOverrides().clear();
                    calculateAndPersistPid(profile);
                    showToast("Tüm manuel override'lar sıfırlandı.", false);
                },
                () -> overlayHost.getChildren().remove(holder[0])
        );
        holder[0] = drawer;
        overlayHost.getChildren().add(drawer);
    }

    private void applyBlackboxCalibration(DroneProfile profile, PidResult calibratedPid, String blackboxPath) {
        try {
            profile.setCalculatedPid(calibratedPid);
            profile.setLastBlackboxPath(blackboxPath);
            hangarService.saveProfile(profile);
            hangarProfiles.setAll(hangarService.loadAllProfiles());
            activeProfile = hangarProfiles.stream()
                    .filter(p -> p.getId().equals(profile.getId()))
                    .findFirst()
                    .orElse(profile);
            sidebar.setProfiles(hangarProfiles, activeProfile, false);
            showView(createDashboard(activeProfile, 2), true);
            showToast("Kalibre edilmiş PID profile uygulandı ve CLI güncellendi.", false);
        } catch (Exception ex) {
            showToast("Kalibrasyon kayıt hatası: " + ex.getMessage(), true);
        }
    }

    private void calculateAndPersistPid(DroneProfile profile) {
        try {
            PidResult result = PidOptimizer.optimize(profile);
            profile.setCalculatedPid(result);
            hangarService.saveProfile(profile);
            hangarProfiles.setAll(hangarService.loadAllProfiles());
            activeProfile = hangarProfiles.stream()
                    .filter(p -> p.getId().equals(profile.getId()))
                    .findFirst()
                    .orElse(profile);
            sidebar.setProfiles(hangarProfiles, activeProfile, false);
            showView(createDashboard(activeProfile, 1), true);
            showToast(String.format("PID hesaplandı ve kaydedildi (TWR %.2f:1, Hover %.0f%%).",
                    result.getTwr(), result.getEstimatedHoverThrottlePercent()), false);
        } catch (Exception ex) {
            showToast("PID hesaplama hatası: " + ex.getMessage(), true);
        }
    }

    private void openProfile(DroneProfile profile) {
        this.activeProfile = profile;
        sidebar.setProfiles(hangarProfiles, activeProfile, false);
        showView(createDashboard(profile, 0), true);
    }

    private void openCreateWizard() {
        sidebar.setProfiles(hangarProfiles, null, true);
        DroneProfile draft = new DroneProfile();
        WizardView wizard = new WizardView(
                draft,
                false,
                savedProfile -> persistAndShow(savedProfile, "Profil kaydedildi: hangar/" + shortId(savedProfile) + ".json"),
                this::returnFromWizard
        );
        showView(wizard, true);
    }

    private void openEditWizard(DroneProfile existing) {
        sidebar.setProfiles(hangarProfiles, existing, true);
        DroneProfile draft = existing.copy();
        WizardView wizard = new WizardView(
                draft,
                true,
                updatedProfile -> persistAndShow(updatedProfile, "Profil güncellendi: " + updatedProfile.getName()),
                this::returnFromWizard
        );
        showView(wizard, true);
    }

    private void persistAndShow(DroneProfile profile, String toastMessage) {
        try {
            hangarService.saveProfile(profile);
            hangarProfiles.setAll(hangarService.loadAllProfiles());
            activeProfile = hangarProfiles.stream()
                    .filter(p -> p.getId().equals(profile.getId()))
                    .findFirst()
                    .orElse(profile);
            sidebar.setProfiles(hangarProfiles, activeProfile, false);
            showView(createDashboard(activeProfile, 0), true);
            showToast(toastMessage, false);
        } catch (Exception ex) {
            showToast("Kayıt hatası: " + ex.getMessage(), true);
        }
    }

    private void returnFromWizard() {
        if (activeProfile != null) {
            openProfile(activeProfile);
        } else if (!hangarProfiles.isEmpty()) {
            openProfile(hangarProfiles.get(0));
        } else {
            sidebar.setProfiles(hangarProfiles, null, false);
            showView(createEmptyHangarView(), true);
        }
    }

    private void confirmDelete(DroneProfile profile) {
        StackPane backdrop = new StackPane();
        backdrop.getStyleClass().add("modal-backdrop");
        backdrop.setAlignment(Pos.CENTER);

        VBox card = new VBox(14);
        card.getStyleClass().add("modal-card");
        card.setMaxWidth(400);
        card.setMaxHeight(Region.USE_PREF_SIZE);

        Label kicker = new Label("HANGAR // PROFİL SİLME");
        kicker.getStyleClass().add("page-kicker");

        Label title = new Label(profile.getName() + " silinsin mi?");
        title.getStyleClass().add("page-title");
        title.setStyle("-fx-font-size: 16px;");
        title.setWrapText(true);

        Label desc = new Label("Bu işlem hangar/" + profile.getId() + ".json dosyasını kalıcı olarak silecektir.");
        desc.getStyleClass().add("page-subtitle");
        desc.setWrapText(true);

        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_RIGHT);

        Button cancelBtn = new Button("Vazgeç");
        cancelBtn.getStyleClass().add("btn-secondary");
        cancelBtn.setFocusTraversable(false);

        Button confirmBtn = new Button("Evet, Sil");
        confirmBtn.getStyleClass().add("btn-danger");
        confirmBtn.setFocusTraversable(false);

        actions.getChildren().addAll(cancelBtn, confirmBtn);
        card.getChildren().addAll(kicker, title, desc, actions);
        backdrop.getChildren().add(card);

        Runnable closeModal = () -> Animations.fadeOutAndRun(backdrop, Duration.millis(150),
                () -> overlayHost.getChildren().remove(backdrop));

        cancelBtn.setOnAction(e -> closeModal.run());
        backdrop.setOnMouseClicked(e -> {
            if (e.getTarget() == backdrop) closeModal.run();
        });
        confirmBtn.setOnAction(e -> {
            closeModal.run();
            try {
                hangarService.deleteProfile(profile.getId());
                hangarProfiles.setAll(hangarService.loadAllProfiles());
                activeProfile = hangarProfiles.isEmpty() ? null : hangarProfiles.get(0);
                sidebar.setProfiles(hangarProfiles, activeProfile, false);
                if (activeProfile != null) {
                    showView(createDashboard(activeProfile, 0), true);
                } else {
                    showView(createEmptyHangarView(), true);
                }
                showToast("Profil silindi: " + profile.getName(), false);
            } catch (Exception ex) {
                showToast("Silme hatası: " + ex.getMessage(), true);
            }
        });

        overlayHost.getChildren().add(backdrop);
        Animations.fadeSlideIn(backdrop, 0, Duration.millis(180), Duration.ZERO);
        Animations.fadeSlideIn(card, 12, Duration.millis(220), Duration.ZERO);
    }

    private VBox createEmptyHangarView() {
        VBox wrapper = new VBox(14);
        wrapper.setAlignment(Pos.CENTER);
        wrapper.setPadding(new Insets(40));
        VBox.setVgrow(wrapper, Priority.ALWAYS);

        Label kicker = new Label("HANGAR // 00 PROFİL");
        kicker.getStyleClass().add("page-kicker");

        Label title = new Label("Hangar boş — İlk İHA'nı ekle");
        title.getStyleClass().add("page-title");

        Label subtitle = new Label("Sol menüden veya aşağıdaki butondan 5 adımlı sihirbazı başlatarak ilk JSON profilini oluştur.");
        subtitle.getStyleClass().add("page-subtitle");

        Button startBtn = new Button("+ Yeni İHA Ekle");
        startBtn.getStyleClass().add("btn-primary");
        startBtn.setFocusTraversable(false);
        startBtn.setOnAction(e -> openCreateWizard());

        wrapper.getChildren().addAll(kicker, title, subtitle, startBtn);
        return wrapper;
    }

    private void showView(Node view, boolean animate) {
        if (!animate || contentHost.getChildren().isEmpty()) {
            contentHost.getChildren().setAll(view);
            if (animate) {
                Animations.fadeSlideIn(view, 12, Duration.millis(260), Duration.ZERO);
            }
            return;
        }
        Node previous = contentHost.getChildren().get(0);
        Animations.slideFadeOut(previous, -20, Duration.millis(140), () -> {
            contentHost.getChildren().setAll(view);
            Animations.slideFadeHorizontal(view, 22, Duration.millis(260));
        });
    }

    private void showToast(String message, boolean error) {
        Label toast = new Label(message);
        toast.getStyleClass().addAll(error ? "toast-error" : "toast-banner", "mono-value");
        toast.setStyle("-fx-font-size: 11px;");
        StackPane.setAlignment(toast, Pos.BOTTOM_CENTER);
        StackPane.setMargin(toast, new Insets(0, 0, 22, 0));

        overlayHost.getChildren().add(toast);
        Animations.fadeSlideIn(toast, 14, Duration.millis(240), Duration.ZERO);

        PauseTransition hold = new PauseTransition(Duration.seconds(2.8));
        hold.setOnFinished(e -> Animations.fadeOutAndRun(toast, Duration.millis(260),
                () -> overlayHost.getChildren().remove(toast)));
        hold.play();
    }

    private String shortId(DroneProfile profile) {
        String id = profile.getId();
        return id != null && id.length() > 8 ? id.substring(0, 8) : id;
    }

    public static void main(String[] args) {
        launch(args);
    }
}
