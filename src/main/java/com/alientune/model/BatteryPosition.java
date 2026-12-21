package com.alientune.model;

/**
 * Battery mounting position relative to the main carbon plate.
 */
public enum BatteryPosition {
    TOP("Üstte (Top Mount)"),
    BOTTOM("Altta (Bottom Mount)");

    private final String displayName;

    BatteryPosition(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
