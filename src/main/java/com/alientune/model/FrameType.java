package com.alientune.model;

/**
 * Supported FPV frame geometries shown as technical blueprint schematics.
 */
public enum FrameType {
    TRUE_X("True-X", "SYMMETRIC / 1:1", 225, 159, 159, 640),
    STRETCHED_X("Stretched-X", "RACING / LONG-Y", 235, 144, 184, 590),
    WIDE_X("Wide-X / Deadcat", "CLEAR-FOV / ASYM", 250, 178, 152, 720),
    H_QUAD("H-Quad", "MODULAR / BOX", 260, 155, 205, 695),
    CINEWHOOP("Cinewhoop", "DUCTED / SAFE", 152, 112, 102, 420),
    LONG_RANGE("Long Range", "7\" CRUISE / EFF", 312, 218, 222, 910);

    private final String displayName;
    private final String tag;
    private final double defaultDiagonal;
    private final double defaultDx;
    private final double defaultDy;
    private final double defaultWeight;

    FrameType(String displayName, String tag,
              double defaultDiagonal, double defaultDx,
              double defaultDy, double defaultWeight) {
        this.displayName = displayName;
        this.tag = tag;
        this.defaultDiagonal = defaultDiagonal;
        this.defaultDx = defaultDx;
        this.defaultDy = defaultDy;
        this.defaultWeight = defaultWeight;
    }

    public String getDisplayName() { return displayName; }
    public String getTag() { return tag; }
    public double getDefaultDiagonal() { return defaultDiagonal; }
    public double getDefaultDx() { return defaultDx; }
    public double getDefaultDy() { return defaultDy; }
    public double getDefaultWeight() { return defaultWeight; }
}
