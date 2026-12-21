package com.alientune.engine;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleConsumer;

/**
 * Parses Betaflight Blackbox Explorer exported .csv files with flexible header matching.
 * Supports streaming read capped to MAX_SAMPLES to keep memory and UI responsive.
 */
public final class BlackboxCsvParser {
    private static final int MAX_SAMPLES = 65_536;

    private BlackboxCsvParser() {}

    public static BlackboxData parse(Path csvPath, DoubleConsumer progressCallback) throws IOException {
        if (csvPath == null || !Files.exists(csvPath)) {
            throw new IOException("CSV dosyası bulunamadı: " + csvPath);
        }

        long totalBytes = Math.max(1L, Files.size(csvPath));
        long bytesRead = 0L;

        try (BufferedReader reader = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            String headerLine = null;
            String line;
            while ((line = reader.readLine()) != null) {
                bytesRead += line.length() + 1L;
                String trimmed = line.trim();
                if (trimmed.isEmpty()) continue;
                // Betaflight Blackbox CSV sometimes starts with metadata lines before the header
                if (trimmed.contains(",") && (
                        trimmed.toLowerCase(Locale.ROOT).contains("gyroadc")
                        || trimmed.toLowerCase(Locale.ROOT).contains("setpoint")
                        || trimmed.toLowerCase(Locale.ROOT).contains("time")
                        || trimmed.toLowerCase(Locale.ROOT).contains("rccommand"))) {
                    headerLine = trimmed;
                    break;
                }
            }

            if (headerLine == null) {
                throw new IOException("Geçerli Blackbox CSV başlık satırı (time / gyroADC / setpoint) bulunamadı.");
            }

            Map<String, Integer> colMap = buildHeaderMap(headerLine);
            int timeIdx = findColumn(colMap, "time", "time (us)", "time_us");
            int g0 = findColumn(colMap, "gyroadc[0]", "gyroadc_0", "gyro[0]", "gyroroll");
            int g1 = findColumn(colMap, "gyroadc[1]", "gyroadc_1", "gyro[1]", "gyropitch");
            int g2 = findColumn(colMap, "gyroadc[2]", "gyroadc_2", "gyro[2]", "gyroyaw");

            int s0 = findColumn(colMap, "setpoint[0]", "setpoint_0", "rccommand[0]", "rccommand_0");
            int s1 = findColumn(colMap, "setpoint[1]", "setpoint_1", "rccommand[1]", "rccommand_1");
            int s2 = findColumn(colMap, "setpoint[2]", "setpoint_2", "rccommand[2]", "rccommand_2");

            int p0 = findColumn(colMap, "axisp[0]", "axisp_0", "proll");
            int i0 = findColumn(colMap, "axisi[0]", "axisi_0", "iroll");
            int d0 = findColumn(colMap, "axisd[0]", "axisd_0", "droll");
            boolean hasAxisPid = (p0 >= 0 && i0 >= 0 && d0 >= 0);

            if (g0 < 0 && g1 < 0) {
                throw new IOException("CSV dosyasında gyroADC[0..2] sütunları bulunamadı.");
            }

            double[] rollGyro = new double[1024];
            double[] pitchGyro = new double[1024];
            double[] yawGyro = new double[1024];
            double[] rollSp = new double[1024];
            double[] pitchSp = new double[1024];
            double[] yawSp = new double[1024];
            double[] rollP = hasAxisPid ? new double[1024] : null;
            double[] rollI = hasAxisPid ? new double[1024] : null;
            double[] rollD = hasAxisPid ? new double[1024] : null;
            List<Double> timeDeltasUs = new ArrayList<>(512);

            double prevTimeUs = Double.NaN;
            double firstTimeUs = Double.NaN;
            double lastTimeUs = Double.NaN;
            int count = 0;

            while ((line = reader.readLine()) != null && count < MAX_SAMPLES) {
                bytesRead += line.length() + 1L;
                if (line.isBlank()) continue;

                String[] parts = line.split(",");
                if (parts.length < 3) continue;

                if (count >= rollGyro.length) {
                    int newCap = Math.min(MAX_SAMPLES, rollGyro.length * 2);
                    rollGyro = Arrays.copyOf(rollGyro, newCap);
                    pitchGyro = Arrays.copyOf(pitchGyro, newCap);
                    yawGyro = Arrays.copyOf(yawGyro, newCap);
                    rollSp = Arrays.copyOf(rollSp, newCap);
                    pitchSp = Arrays.copyOf(pitchSp, newCap);
                    yawSp = Arrays.copyOf(yawSp, newCap);
                    if (hasAxisPid) {
                        rollP = Arrays.copyOf(rollP, newCap);
                        rollI = Arrays.copyOf(rollI, newCap);
                        rollD = Arrays.copyOf(rollD, newCap);
                    }
                }

                if (timeIdx >= 0 && timeIdx < parts.length) {
                    double t = parseDoubleSafe(parts[timeIdx]);
                    if (!Double.isNaN(t)) {
                        if (Double.isNaN(firstTimeUs)) firstTimeUs = t;
                        if (!Double.isNaN(prevTimeUs) && t > prevTimeUs && timeDeltasUs.size() < 2048) {
                            timeDeltasUs.add(t - prevTimeUs);
                        }
                        prevTimeUs = t;
                        lastTimeUs = t;
                    }
                }

                rollGyro[count] = getSafe(parts, g0);
                pitchGyro[count] = getSafe(parts, g1);
                yawGyro[count] = getSafe(parts, g2);
                rollSp[count] = getSafe(parts, s0);
                pitchSp[count] = getSafe(parts, s1);
                yawSp[count] = getSafe(parts, s2);
                if (hasAxisPid) {
                    rollP[count] = getSafe(parts, p0);
                    rollI[count] = getSafe(parts, i0);
                    rollD[count] = getSafe(parts, d0);
                }
                count++;

                if (progressCallback != null && (count % 1024 == 0)) {
                    progressCallback.accept(Math.min(0.65, (double) bytesRead / totalBytes * 0.65));
                }
            }

            if (count < 64) {
                throw new IOException("FFT ve Step Response analizi için yeterli örnek yok (minimum 64 satır).");
            }

            double sampleRateHz = estimateSampleRateHz(timeDeltasUs);
            double durationSec = (!Double.isNaN(firstTimeUs) && !Double.isNaN(lastTimeUs) && lastTimeUs > firstTimeUs)
                    ? (lastTimeUs - firstTimeUs) / 1_000_000.0
                    : count / sampleRateHz;

            if (progressCallback != null) progressCallback.accept(0.70);

            return new BlackboxData(
                    csvPath.toAbsolutePath().toString(),
                    sampleRateHz,
                    count,
                    durationSec,
                    Arrays.copyOf(rollGyro, count),
                    Arrays.copyOf(pitchGyro, count),
                    Arrays.copyOf(yawGyro, count),
                    Arrays.copyOf(rollSp, count),
                    Arrays.copyOf(pitchSp, count),
                    Arrays.copyOf(yawSp, count),
                    hasAxisPid ? Arrays.copyOf(rollP, count) : null,
                    hasAxisPid ? Arrays.copyOf(rollI, count) : null,
                    hasAxisPid ? Arrays.copyOf(rollD, count) : null
            );
        }
    }

    private static Map<String, Integer> buildHeaderMap(String headerLine) {
        Map<String, Integer> map = new HashMap<>();
        String[] cols = headerLine.split(",");
        for (int i = 0; i < cols.length; i++) {
            String key = cols[i].replace("\"", "").trim().toLowerCase(Locale.ROOT);
            map.putIfAbsent(key, i);
        }
        return map;
    }

    private static int findColumn(Map<String, Integer> map, String... aliases) {
        for (String alias : aliases) {
            Integer idx = map.get(alias);
            if (idx != null) return idx;
        }
        return -1;
    }

    private static double getSafe(String[] parts, int idx) {
        if (idx < 0 || idx >= parts.length) return 0.0;
        double val = parseDoubleSafe(parts[idx]);
        return Double.isNaN(val) ? 0.0 : val;
    }

    private static double parseDoubleSafe(String raw) {
        if (raw == null) return Double.NaN;
        String s = raw.replace("\"", "").trim();
        if (s.isEmpty()) return Double.NaN;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static double estimateSampleRateHz(List<Double> deltasUs) {
        if (deltasUs.isEmpty()) {
            return 2000.0; // standard Betaflight blackbox default
        }
        double[] arr = deltasUs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double medianUs = arr[arr.length / 2];
        if (medianUs <= 10.0) return 2000.0;
        double hz = 1_000_000.0 / medianUs;
        return Math.max(100.0, Math.min(16_000.0, hz));
    }
}
