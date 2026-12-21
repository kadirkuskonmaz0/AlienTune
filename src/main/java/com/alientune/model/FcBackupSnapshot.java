package com.alientune.model;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable-style backup snapshot read from a connected flight controller via CLI
 * ('version' + 'diff all'). Stored both inside DroneProfile.initialBackup and as an
 * independent JSON file under backups/<droneName>_<timestamp>.json.
 */
public class FcBackupSnapshot {
    private String timestamp;
    private String firmwareVersion;
    private String craftName;
    private String rawDiff;
    private String rawDump;
    private Map<String, String> parsedSettings = new LinkedHashMap<>();

    public FcBackupSnapshot() {
        this.timestamp = Instant.now().toString();
    }

    public FcBackupSnapshot(String timestamp, String firmwareVersion, String craftName,
                            String rawDiff, String rawDump, Map<String, String> parsedSettings) {
        this.timestamp = timestamp != null ? timestamp : Instant.now().toString();
        this.firmwareVersion = firmwareVersion;
        this.craftName = craftName;
        this.rawDiff = rawDiff;
        this.rawDump = rawDump;
        this.parsedSettings = parsedSettings != null ? new LinkedHashMap<>(parsedSettings) : new LinkedHashMap<>();
    }

    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }

    public String getFirmwareVersion() { return firmwareVersion; }
    public void setFirmwareVersion(String firmwareVersion) { this.firmwareVersion = firmwareVersion; }

    public String getCraftName() { return craftName; }
    public void setCraftName(String craftName) { this.craftName = craftName; }

    public String getRawDiff() { return rawDiff; }
    public void setRawDiff(String rawDiff) { this.rawDiff = rawDiff; }

    public String getRawDump() { return rawDump; }
    public void setRawDump(String rawDump) { this.rawDump = rawDump; }

    public Map<String, String> getParsedSettings() {
        if (parsedSettings == null) parsedSettings = new LinkedHashMap<>();
        return parsedSettings;
    }
    public void setParsedSettings(Map<String, String> parsedSettings) {
        this.parsedSettings = parsedSettings != null ? parsedSettings : new LinkedHashMap<>();
    }
}
