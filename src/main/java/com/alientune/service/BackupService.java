package com.alientune.service;

import com.alientune.model.DroneProfile;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Exports and imports complete AlienTune backup packages (.alientune.json / .json)
 * containing geometry, CoG/Z offsets, FlightFeelProfile, parameterOverrides,
 * calculatedPid, and FcBackupSnapshot.
 */
public class BackupService {
    public static final String FORMAT_ID = "ALIENTUNE_BACKUP";
    public static final int FORMAT_VERSION = 1;

    private final ObjectMapper mapper;

    public record BackupEnvelope(
            String format,
            int version,
            String exportedAt,
            DroneProfile profile
    ) {}

    public BackupService() {
        this.mapper = new ObjectMapper();
        this.mapper.registerModule(new JavaTimeModule());
        this.mapper.enable(SerializationFeature.INDENT_OUTPUT);
        this.mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.mapper.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    /**
     * Generates a clean default backup filename like APEX_5_backup_20261221_173800.alientune.json.
     */
    public static String suggestFileName(DroneProfile profile) {
        String rawName = (profile != null && profile.getName() != null && !profile.getName().isBlank())
                ? profile.getName() : "drone";
        String safe = rawName.replaceAll("[^a-zA-Z0-9_-]", "_").replaceAll("_+", "_");
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        return safe + "_backup_" + ts + ".alientune.json";
    }

    /**
     * Exports a DroneProfile as a versioned AlienTune backup package JSON file.
     */
    public void exportProfile(DroneProfile profile, File targetFile) throws IOException {
        if (profile == null) {
            throw new IOException("Yedeklenecek profil seçili değil.");
        }
        if (targetFile == null) {
            throw new IOException("Geçerli bir kayıt dosyası seçilmedi.");
        }
        BackupEnvelope envelope = new BackupEnvelope(
                FORMAT_ID,
                FORMAT_VERSION,
                Instant.now().toString(),
                profile
        );
        mapper.writeValue(targetFile, envelope);
    }

    /**
     * Imports a DroneProfile from either a versioned AlienTune backup envelope
     * or a plain DroneProfile JSON file, validating required structure safely.
     */
    public DroneProfile importProfile(File sourceFile) throws IOException {
        if (sourceFile == null || !sourceFile.exists()) {
            throw new IOException("Seçilen yedek dosyası bulunamadı.");
        }

        JsonNode root;
        try {
            root = mapper.readTree(sourceFile);
        } catch (IOException ex) {
            throw new IOException("Dosya geçerli bir JSON formatında değil: " + ex.getMessage(), ex);
        }

        if (root == null || !root.isObject()) {
            throw new IOException("Yedek dosyası şeması geçersiz (JSON nesnesi bekleniyor).");
        }

        DroneProfile profile;
        if (root.has("format") && FORMAT_ID.equals(root.get("format").asText()) && root.has("profile")) {
            JsonNode profileNode = root.get("profile");
            if (profileNode == null || !profileNode.isObject()) {
                throw new IOException("Yedek paketi içindeki 'profile' bölümü eksik veya bozuk.");
            }
            profile = mapper.treeToValue(profileNode, DroneProfile.class);
        } else if (root.has("name") && (root.has("frameType") || root.has("diagonalMm"))) {
            // Backward-compatible import of raw hangar/<id>.json files
            profile = mapper.treeToValue(root, DroneProfile.class);
        } else {
            throw new IOException("Bu dosya geçerli bir AlienTune yedek paketi değil (uyumsuz şema).");
        }

        if (profile == null) {
            throw new IOException("Profil verisi okunamadı.");
        }
        if (profile.getId() == null || profile.getId().isBlank()) {
            profile.setId(UUID.randomUUID().toString());
        }
        if (profile.getName() == null || profile.getName().isBlank()) {
            profile.setName("İÇE AKTARILAN İHA");
        }
        if (profile.getCreatedAt() == null) {
            profile.setCreatedAt(Instant.now());
        }
        return profile;
    }
}
