package com.alientune.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Scans Windows USB / DFU devices via PowerShell Get-PnpDevice and provides
 * one-click STM32 DFU driver repair (pnputil) and external tool launchers.
 */
public class DriverFixerService {

    public enum DeviceBadge {
        READY("[HAZIR]"),
        DFU_MODE("[DFU MODU]"),
        MISSING_DRIVER("[SÜRÜCÜ EKSİK]");

        private final String label;

        DeviceBadge(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public record UsbDeviceEntry(String name, String instanceId, String pnpStatus, DeviceBadge badge) {}

    private final Path driversDir;
    private final Path toolsDir;

    public DriverFixerService() {
        this.driversDir = Path.of("drivers");
        this.toolsDir = Path.of("tools");
        ensureFolders();
    }

    private void ensureFolders() {
        try {
            if (!Files.exists(driversDir)) Files.createDirectories(driversDir);
            if (!Files.exists(toolsDir)) Files.createDirectories(toolsDir);
        } catch (IOException ignored) {}
    }

    /**
     * Scans connected USB/Ports devices using PowerShell Get-PnpDevice,
     * highlighting STM32 DFU (0483:DF11) and devices with Status != OK.
     */
    public List<UsbDeviceEntry> scanUsbDevices() {
        List<UsbDeviceEntry> results = new ArrayList<>();
        String psCmd = "Get-PnpDevice -PresentOnly | "
                + "Where-Object { $_.Class -in @('Ports','USB','USBDevice','libusbK','WinUSB','Unknown') -or $_.InstanceId -like '*0483*' } | "
                + "Select-Object -First 40 Status, FriendlyName, InstanceId | "
                + "ForEach-Object { \"$($_.Status)|$($_.FriendlyName)|$($_.InstanceId)\" }";

        try {
            ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-Command", psCmd);
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String[] parts = line.split("\\|", 3);
                    if (parts.length < 3) continue;
                    String status = parts[0].trim();
                    String name = parts[1].trim().isEmpty() ? "Bilinmeyen USB Cihazı" : parts[1].trim();
                    String instId = parts[2].trim();

                    String upperId = instId.toUpperCase(Locale.ROOT);
                    String upperName = name.toUpperCase(Locale.ROOT);
                    boolean isDfu = (upperId.contains("VID_0483") && upperId.contains("PID_DF11"))
                            || upperName.contains("BOOTLOADER")
                            || upperName.contains("STM32 DFU");
                    boolean hasError = !status.equalsIgnoreCase("OK");

                    // Prioritize FC/DFU/Ports/error devices to keep the table clean and relevant
                    boolean relevant = isDfu || hasError
                            || upperId.contains("VID_0483")
                            || upperName.contains("COM")
                            || upperName.contains("STM32")
                            || upperName.contains("BETAFLIGHT")
                            || upperName.contains("SERIAL")
                            || upperName.contains("UART")
                            || upperName.contains("CP210")
                            || upperName.contains("CH340");

                    if (!relevant) continue;

                    DeviceBadge badge = isDfu
                            ? DeviceBadge.DFU_MODE
                            : (hasError ? DeviceBadge.MISSING_DRIVER : DeviceBadge.READY);
                    results.add(new UsbDeviceEntry(name, instId, status, badge));
                }
            }
            proc.waitFor();
        } catch (Exception e) {
            results.add(new UsbDeviceEntry(
                    "PowerShell USB taraması çalıştırılamadı: " + e.getMessage(),
                    "-", "ERROR", DeviceBadge.MISSING_DRIVER
            ));
        }
        return results;
    }

    /**
     * Installs drivers/stm32_dfu.inf via elevated pnputil if present;
     * otherwise guides the user on where to place the driver file.
     */
    public String repairDfuDriver() {
        ensureFolders();
        Path infPath = driversDir.resolve("stm32_dfu.inf").toAbsolutePath();
        if (!Files.exists(infPath)) {
            return "drivers/stm32_dfu.inf dosyası bulunamadı.\n"
                    + "Otomatik WinUSB onarımı için STM32 DFU sürücü dosyasını bu konuma yerleştirin:\n"
                    + infPath + "\n"
                    + "Alternatif olarak tools/ klasöründen Zadig veya ImpulseRC Driver Fixer kullanabilirsiniz.";
        }
        try {
            String psArgs = String.format(
                    "Start-Process -FilePath 'pnputil.exe' -ArgumentList '/add-driver \"%s\" /install' -Verb RunAs -Wait",
                    infPath.toString().replace("'", "''")
            );
            ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-Command", psArgs);
            Process proc = pb.start();
            int code = proc.waitFor();
            return code == 0
                    ? "pnputil sürücü yükleme komutu yönetici izniyle tamamlandı (Çıkış kodu: 0). Lütfen 'USB / DFU Tara' ile doğrulayın."
                    : "pnputil komutu çıkış kodu: " + code + " (UAC iptal edilmiş olabilir).";
        } catch (Exception e) {
            return "Sürücü onarımı başlatılamadı: " + e.getMessage();
        }
    }

    /**
     * Launches an optional external helper tool (zadig.exe / ImpulseRC_Driver_Fixer.exe) from tools/.
     */
    public String launchTool(String exeFileName) {
        ensureFolders();
        Path toolPath = toolsDir.resolve(exeFileName).toAbsolutePath();
        if (!Files.exists(toolPath)) {
            return exeFileName + " bulunamadı. Kullanmak için dosyayı şu klasöre kopyalayın:\n" + toolPath;
        }
        try {
            new ProcessBuilder(toolPath.toString()).directory(toolsDir.toFile()).start();
            return exeFileName + " başlatıldı.";
        } catch (IOException e) {
            return exeFileName + " başlatılamadı: " + e.getMessage();
        }
    }
}
