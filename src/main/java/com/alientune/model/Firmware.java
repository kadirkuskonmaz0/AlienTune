package com.alientune.model;

/**
 * Supported flight controller firmware platforms.
 */
public enum Firmware {
    BETAFLIGHT("Betaflight", "BF 4.5 // ACRO & PID",
            "Freestyle, yarış ve düşük gecikmeli FPV tuning profilleri için standart kontrolcü yazılımı.", 8000),
    INAV("INAV", "INAV 7.x // NAV & LR",
            "Uzun menzil (Long Range), GPS navigasyon ve verimli seyir uçuşları için ideal.", 4000),
    ARDUPILOT("ArduPilot", "ARDU // AUTONOMOUS",
            "Otonom görev, stabilizasyon ve gelişmiş telemetri/navigasyon platformu.", 400);

    private final String displayName;
    private final String tag;
    private final String description;
    private final int defaultLoopFreqHz;

    Firmware(String displayName, String tag, String description, int defaultLoopFreqHz) {
        this.displayName = displayName;
        this.tag = tag;
        this.description = description;
        this.defaultLoopFreqHz = defaultLoopFreqHz;
    }

    public String getDisplayName() { return displayName; }
    public String getTag() { return tag; }
    public String getDescription() { return description; }
    public int getDefaultLoopFreqHz() { return defaultLoopFreqHz; }
}
