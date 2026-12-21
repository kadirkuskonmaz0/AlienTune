package com.alientune.service;

import com.alientune.model.DroneProfile;
import com.alientune.model.FcBackupSnapshot;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Persists DroneProfile entities as pretty-printed JSON files under ./hangar/<id>.json.
 */
public class HangarService {
    private static final String DEFAULT_DIR_NAME = "hangar";

    private final Path hangarDir;
    private final ObjectMapper mapper;

    public HangarService() {
        this(Path.of(DEFAULT_DIR_NAME));
    }

    public HangarService(Path hangarDir) {
        this.hangarDir = hangarDir;
        this.mapper = new ObjectMapper();
        this.mapper.registerModule(new JavaTimeModule());
        this.mapper.enable(SerializationFeature.INDENT_OUTPUT);
        this.mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.mapper.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        ensureDirectoryExists();
    }

    public Path getHangarDir() {
        return hangarDir;
    }

    private void ensureDirectoryExists() {
        try {
            if (!Files.exists(hangarDir)) {
                Files.createDirectories(hangarDir);
            }
        } catch (IOException e) {
            throw new RuntimeException("hangar/ klasörü oluşturulamadı: " + hangarDir.toAbsolutePath(), e);
        }
    }

    /**
     * Loads all valid JSON drone profiles from hangar/ sorted by creation date (oldest first).
     */
    public List<DroneProfile> loadAllProfiles() {
        ensureDirectoryExists();
        List<DroneProfile> profiles = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(hangarDir, "*.json")) {
            for (Path file : stream) {
                try {
                    DroneProfile profile = mapper.readValue(file.toFile(), DroneProfile.class);
                    if (profile != null && profile.getId() != null && !profile.getId().isBlank()) {
                        profiles.add(profile);
                    }
                } catch (IOException ex) {
                    System.err.println("[HangarService] Profil okunamadı: " + file + " -> " + ex.getMessage());
                }
            }
        } catch (IOException e) {
            System.err.println("[HangarService] hangar/ klasörü okunamadı: " + e.getMessage());
        }
        profiles.sort(Comparator.comparing(
                p -> p.getCreatedAt() != null ? p.getCreatedAt() : Instant.EPOCH
        ));
        return profiles;
    }

    /**
     * Saves (or updates) a drone profile to hangar/<id>.json in pretty-printed JSON format.
     */
    public void saveProfile(DroneProfile profile) {
        if (profile == null) {
            throw new IllegalArgumentException("Profil null olamaz.");
        }
        ensureDirectoryExists();
        if (profile.getId() == null || profile.getId().isBlank()) {
            profile.setId(UUID.randomUUID().toString());
        }
        if (profile.getCreatedAt() == null) {
            profile.setCreatedAt(Instant.now());
        }
        Path target = hangarDir.resolve(profile.getId() + ".json");
        try {
            mapper.writeValue(target.toFile(), profile);
        } catch (IOException e) {
            throw new RuntimeException("Profil kaydedilemedi: " + target.toAbsolutePath(), e);
        }
    }

    /**
     * Deletes the JSON file hangar/<id>.json if it exists.
     */
    public boolean deleteProfile(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        Path target = hangarDir.resolve(id + ".json");
        try {
            return Files.deleteIfExists(target);
        } catch (IOException e) {
            throw new RuntimeException("Profil silinemedi: " + target.toAbsolutePath(), e);
        }
    }

    /**
     * Writes an independent backup snapshot JSON under backups/<droneName>_<timestamp>.json.
     */
    public Path saveBackupSnapshot(String droneName, FcBackupSnapshot snapshot) {
        if (snapshot == null) {
            throw new IllegalArgumentException("Snapshot null olamaz.");
        }
        Path backupsDir = Path.of("backups");
        try {
            if (!Files.exists(backupsDir)) {
                Files.createDirectories(backupsDir);
            }
            String safeName = (droneName == null || droneName.isBlank() ? "drone" : droneName)
                    .replaceAll("[^a-zA-Z0-9_-]", "_");
            String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            Path target = backupsDir.resolve(safeName + "_" + ts + ".json");
            mapper.writeValue(target.toFile(), snapshot);
            return target;
        } catch (IOException e) {
            throw new RuntimeException("Yedek snapshot kaydedilemedi: " + e.getMessage(), e);
        }
    }
}
