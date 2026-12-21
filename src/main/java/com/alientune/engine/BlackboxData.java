package com.alientune.engine;

/**
 * Compact in-memory representation of parsed Betaflight Blackbox CSV telemetry.
 * Optional axisP/I/D arrays are populated when present for ARX System Identification.
 */
public record BlackboxData(
        String sourcePath,
        double sampleRateHz,
        int totalSamples,
        double durationSeconds,
        double[] rollGyro,
        double[] pitchGyro,
        double[] yawGyro,
        double[] rollSetpoint,
        double[] pitchSetpoint,
        double[] yawSetpoint,
        double[] rollAxisP,
        double[] rollAxisI,
        double[] rollAxisD
) {
    public boolean hasPidAxisData() {
        return rollAxisP != null && rollAxisI != null && rollAxisD != null
                && rollAxisP.length >= 64;
    }
}
