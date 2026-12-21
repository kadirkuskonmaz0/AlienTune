package com.alientune.service;

import com.alientune.model.FcBackupSnapshot;
import com.fazecast.jSerialComm.SerialPort;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * USB / Serial flight controller communication service powered by jSerialComm.
 * All blocking operations should be invoked from background javafx.concurrent.Task threads.
 */
public class SerialFcService {
    private static final int BAUD_RATE = 115200;
    private static final int CLI_LINE_DELAY_MS = 40;

    public record PortInfo(String systemPortName, String description) {
        @Override
        public String toString() {
            if (description == null || description.isBlank()
                    || description.equalsIgnoreCase(systemPortName)) {
                return systemPortName;
            }
            return systemPortName + " — " + description;
        }
    }

    public record VerifyResult(boolean verified, String firmwareLine, String rawLog) {}

    private volatile String lastNativeError = null;

    public String getLastNativeError() {
        return lastNativeError;
    }

    /**
     * Lists all active system COM/USB serial ports.
     * Guards against native library loading failures (e.g., restricted native access on newer JDKs).
     */
    public List<PortInfo> listPorts() {
        return listPorts(null);
    }

    public List<PortInfo> listPorts(Consumer<String> logger) {
        List<PortInfo> list = new ArrayList<>();
        try {
            lastNativeError = null;
            SerialPort[] ports = SerialPort.getCommPorts();
            for (SerialPort p : ports) {
                String desc = p.getDescriptivePortName();
                if (desc == null || desc.isBlank()) {
                    desc = p.getPortDescription();
                }
                list.add(new PortInfo(p.getSystemPortName(), desc != null ? desc : ""));
            }
        } catch (Throwable t) {
            lastNativeError = t.getClass().getSimpleName() + ": " + t.getMessage();
            log(logger, "[UYARI] Seri port sürücüsü (jSerialComm) yüklenemedi: " + lastNativeError);
            log(logger, "[İPUCU] JVM argümanı olarak '--enable-native-access=ALL-UNNAMED' eklendiğinden emin olun.");
        }
        return list;
    }

    /**
     * Connects at 115200 baud, enters CLI ('#'), sends 'version',
     * and verifies the response contains the expected firmware name.
     */
    public VerifyResult connectAndVerify(String portName, String expectedFirmware, Consumer<String> logger) {
        SerialPort port = openPort(portName);
        if (port == null) {
            log(logger, "[HATA] Port açılamadı: " + portName);
            return new VerifyResult(false, "", "Port açılamadı: " + portName);
        }
        try {
            log(logger, "[BAĞLANDI] " + portName + " @ " + BAUD_RATE + " baud");
            // Enter CLI mode
            sendLine(port, "#");
            log(logger, "> #");
            sleepQuiet(220);
            String intro = readAvailable(port, 450);
            if (!intro.isBlank()) log(logger, intro.trim());

            // Query firmware version
            sendLine(port, "version");
            log(logger, "> version");
            String resp = readAvailable(port, 850);
            String combined = (intro + "\n" + resp).trim();
            if (!resp.isBlank()) log(logger, resp.trim());

            String needle = (expectedFirmware == null || expectedFirmware.isBlank())
                    ? "betaflight"
                    : expectedFirmware.trim().toLowerCase(Locale.ROOT);
            boolean ok = combined.toLowerCase(Locale.ROOT).contains(needle)
                    || combined.toLowerCase(Locale.ROOT).contains("betaflight");

            String firstLine = resp.lines()
                    .map(String::trim)
                    .filter(s -> !s.isEmpty() && !s.equals("#") && !s.equalsIgnoreCase("version"))
                    .findFirst()
                    .orElse(ok ? "Doğrulandı" : "Yanıt alınamadı");

            log(logger, ok
                    ? "[DOĞRULANDI] " + firstLine
                    : "[UYARI] Beklenen firmware (" + expectedFirmware + ") yanıtta bulunamadı.");
            return new VerifyResult(ok, firstLine, combined);
        } finally {
            closeQuiet(port);
        }
    }

    /**
     * Reads the current CLI 'diff' output from the connected flight controller.
     */
    public String readDiff(String portName, Consumer<String> logger) {
        SerialPort port = openPort(portName);
        if (port == null) {
            throw new IllegalStateException("Port açılamadı: " + portName);
        }
        try {
            sendLine(port, "#");
            log(logger, "> #");
            sleepQuiet(200);
            readAvailable(port, 350);

            sendLine(port, "diff");
            log(logger, "> diff");
            String diff = readAvailable(port, 1600).trim();
            log(logger, "[OK] diff çıktısı okundu (" + diff.length() + " karakter).");
            return diff;
        } finally {
            closeQuiet(port);
        }
    }

    /**
     * Streams non-comment CLI 'set ...' lines to the FC with safe pacing,
     * sends 'save', and cleanly closes the serial port.
     */
    public int writeCliCommands(String portName, String cliScript, Consumer<String> logger) {
        SerialPort port = openPort(portName);
        if (port == null) {
            throw new IllegalStateException("Port açılamadı: " + portName);
        }
        int sentCount = 0;
        try {
            sendLine(port, "#");
            log(logger, "> #");
            sleepQuiet(220);
            readAvailable(port, 350);

            for (String raw : cliScript.split("\\R")) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.equalsIgnoreCase("save")) continue;

                sendLine(port, line);
                log(logger, "> " + line);
                sentCount++;
                sleepQuiet(CLI_LINE_DELAY_MS);
                String ack = readAvailable(port, 60);
                if (!ack.isBlank()) {
                    log(logger, "< " + ack.trim());
                }
            }

            // Final save & reboot
            sendLine(port, "save");
            log(logger, "> save");
            sleepQuiet(250);
            String saveAck = readAvailable(port, 500);
            if (!saveAck.isBlank()) log(logger, "< " + saveAck.trim());
            log(logger, "[TAMAMLANDI] " + sentCount + " komut karta yazıldı ve kaydedildi.");
            return sentCount;
        } finally {
            closeQuiet(port);
        }
    }

    /**
     * Reads 'version' + 'diff all' from the connected flight controller and parses
     * craft_name, firmware version, PID/filter settings, and dshot_bidir into a backup snapshot.
     */
    public FcBackupSnapshot readFullSnapshot(String portName, Consumer<String> logger) {
        SerialPort port = openPort(portName);
        if (port == null) {
            throw new IllegalStateException("Port açılamadı: " + portName);
        }
        try {
            log(logger, "[SNAPSHOT] " + portName + " @ " + BAUD_RATE + " baud bağlanıldı.");
            sendLine(port, "#");
            log(logger, "> #");
            sleepQuiet(220);
            readAvailable(port, 350);

            sendLine(port, "version");
            log(logger, "> version");
            String versionResp = readAvailable(port, 750);

            sendLine(port, "diff all");
            log(logger, "> diff all");
            String diffResp = readAvailable(port, 2200);

            FcBackupSnapshot snap = parseSnapshotText(versionResp, diffResp);
            log(logger, "[OK] Yedek alındı: " + snap.getCraftName() + " | "
                    + snap.getFirmwareVersion() + " (" + snap.getParsedSettings().size() + " ayar)");
            return snap;
        } finally {
            closeQuiet(port);
        }
    }

    /**
     * Restores a previously saved FcBackupSnapshot back onto the flight controller.
     */
    public int restoreSnapshot(String portName, FcBackupSnapshot snapshot, Consumer<String> logger) {
        if (snapshot == null) {
            throw new IllegalArgumentException("Geri yüklenecek yedek (snapshot) bulunamadı.");
        }
        String script = (snapshot.getRawDiff() != null && !snapshot.getRawDiff().isBlank())
                ? snapshot.getRawDiff()
                : buildScriptFromParsed(snapshot.getParsedSettings());
        log(logger, "[RESTORE] İlk yedek geri yükleniyor: " + snapshot.getTimestamp());
        return writeCliCommands(portName, script, logger);
    }

    /**
     * Pure parser extracting craft_name, firmware version, PID/filter settings, and dshot_bidir
     * from CLI 'version' and 'diff all' text.
     */
    public static FcBackupSnapshot parseSnapshotText(String versionText, String diffText) {
        String fwVersion = "Betaflight";
        if (versionText != null) {
            for (String line : versionText.split("\\R")) {
                String t = line.trim();
                if (t.toLowerCase(Locale.ROOT).contains("betaflight")
                        || t.toLowerCase(Locale.ROOT).contains("inav")
                        || t.toLowerCase(Locale.ROOT).contains("ardupilot")) {
                    fwVersion = t.replaceFirst("^#\\s*", "");
                    break;
                }
            }
        }

        String craftName = "";
        Map<String, String> settings = new LinkedHashMap<>();
        if (diffText != null) {
            for (String raw : diffText.split("\\R")) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String lower = line.toLowerCase(Locale.ROOT);
                if (lower.startsWith("set ")) {
                    String rest = line.substring(4);
                    int eq = rest.indexOf('=');
                    if (eq > 0) {
                        String key = rest.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                        String val = rest.substring(eq + 1).trim();
                        settings.put(key, val);
                        if (key.equals("craft_name")) {
                            craftName = val;
                        }
                    }
                } else if (lower.startsWith("name ")) {
                    craftName = line.substring(5).trim();
                }
            }
        }

        if (craftName.isBlank()) {
            craftName = "IMPORTED_FC";
        }
        return new FcBackupSnapshot(
                Instant.now().toString(),
                fwVersion,
                craftName,
                diffText != null ? diffText : "",
                null,
                settings
        );
    }

    private static String buildScriptFromParsed(Map<String, String> parsed) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : parsed.entrySet()) {
            sb.append("set ").append(e.getKey()).append(" = ").append(e.getValue()).append("\n");
        }
        return sb.toString();
    }

    private SerialPort openPort(String portName) {
        SerialPort port = SerialPort.getCommPort(portName);
        port.setBaudRate(BAUD_RATE);
        port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING, 250, 250);
        return port.openPort() ? port : null;
    }

    private void sendLine(SerialPort port, String line) {
        try {
            OutputStream out = port.getOutputStream();
            out.write((line + "\r\n").getBytes(StandardCharsets.US_ASCII));
            out.flush();
        } catch (IOException e) {
            throw new RuntimeException("Seri port yazma hatası: " + e.getMessage(), e);
        }
    }

    private String readAvailable(SerialPort port, int waitMs) {
        StringBuilder sb = new StringBuilder();
        byte[] buf = new byte[1024];
        long deadline = System.currentTimeMillis() + waitMs;
        try {
            InputStream in = port.getInputStream();
            while (System.currentTimeMillis() < deadline) {
                int avail = port.bytesAvailable();
                if (avail > 0) {
                    int n = in.read(buf, 0, Math.min(buf.length, avail));
                    if (n > 0) {
                        sb.append(new String(buf, 0, n, StandardCharsets.US_ASCII));
                        deadline = Math.max(deadline, System.currentTimeMillis() + 80);
                    }
                } else {
                    sleepQuiet(25);
                }
            }
        } catch (IOException ignored) {
            // Port may close during FC reboot after 'save'
        }
        return sb.toString();
    }

    private void closeQuiet(SerialPort port) {
        try {
            if (port != null && port.isOpen()) {
                port.closePort();
            }
        } catch (Exception ignored) {}
    }

    private void sleepQuiet(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void log(Consumer<String> logger, String msg) {
        if (logger != null) logger.accept(msg);
    }
}
