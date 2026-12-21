package com.alientune.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Persistent FPV drone profile stored as JSON under hangar/<id>.json.
 */
public class DroneProfile {
    // Identity
    private String id;
    private String name;
    private FrameType frameType;
    private Instant createdAt;

    // Geometry
    private double diagonalMm;
    private double armDxMm;
    private double armDyMm;
    private double auwGrams;
    private double motorWeightGrams;
    private boolean hasActionCam;
    private double camWeightGrams;
    private BatteryPosition batteryPosition;

    // Visual / calculated CoG and battery/camera placement
    private double cogOffsetX;
    private double cogOffsetY;
    private double cogOffsetZ;
    private double batteryWeightGrams;
    private double batteryOffsetYMm;
    private Double batteryOffsetZMm; // null on legacy JSON -> defaults to +20 (TOP) / -20 (BOTTOM)
    private Double camOffsetZMm;     // null on legacy JSON -> defaults to +25 if hasActionCam else 0

    // Power & Thrust
    private int batteryCells;
    private int batteryMah;
    private int batteryC;
    private String motorStator;
    private int motorKv;
    private double propDiameterInch;
    private double propPitch;
    private int propBlades;

    // Controller & Target
    private Firmware firmware;
    private int loopFreqHz;
    private FlightStyle flightStyle;
    private FlightFeelProfile flightFeel;

    // Calculated PID, parameter overrides, backups & Blackbox links
    private PidResult calculatedPid;
    private FcBackupSnapshot initialBackup;
    private Map<String, Double> parameterOverrides = new LinkedHashMap<>();
    private Map<String, Double> systemIdParams = new LinkedHashMap<>();
    private String lastDiffText;
    private String lastBlackboxPath;
    private String linkedBlackboxPath;

    /**
     * Default constructor creating a new profile with sensible defaults and a fresh UUID.
     */
    public DroneProfile() {
        this.id = UUID.randomUUID().toString();
        this.name = "";
        this.frameType = FrameType.TRUE_X;
        this.createdAt = Instant.now();

        this.diagonalMm = frameType.getDefaultDiagonal();
        this.armDxMm = frameType.getDefaultDx();
        this.armDyMm = frameType.getDefaultDy();
        this.auwGrams = frameType.getDefaultWeight();
        this.motorWeightGrams = 33.5;
        this.hasActionCam = false;
        this.camWeightGrams = 0.0;
        this.batteryPosition = BatteryPosition.TOP;

        this.cogOffsetX = 0.0;
        this.cogOffsetY = 0.0;
        this.cogOffsetZ = 0.0;
        this.batteryWeightGrams = 0.0; // 0 means auto-estimate from cells & mAh
        this.batteryOffsetYMm = 0.0;
        this.batteryOffsetZMm = null;  // auto: +20.0 (TOP) / -20.0 (BOTTOM)
        this.camOffsetZMm = null;      // auto: +25.0 if hasActionCam else 0.0

        this.batteryCells = 6;
        this.batteryMah = 1300;
        this.batteryC = 120;
        this.motorStator = "2207";
        this.motorKv = 1950;
        this.propDiameterInch = 5.1;
        this.propPitch = 4.3;
        this.propBlades = 3;

        this.firmware = Firmware.BETAFLIGHT;
        this.loopFreqHz = firmware.getDefaultLoopFreqHz();
        this.flightStyle = FlightStyle.FREESTYLE;
        this.flightFeel = FlightFeelProfile.fromPreset(this.flightStyle);

        this.calculatedPid = null;
        this.lastDiffText = null;
        this.lastBlackboxPath = null;
    }

    public void applyFrameDefaults(FrameType type) {
        this.frameType = type;
        this.diagonalMm = type.getDefaultDiagonal();
        this.armDxMm = type.getDefaultDx();
        this.armDyMm = type.getDefaultDy();
        this.auwGrams = type.getDefaultWeight();
    }

    public DroneProfile copy() {
        DroneProfile c = new DroneProfile();
        c.id = this.id;
        c.name = this.name;
        c.frameType = this.frameType;
        c.createdAt = this.createdAt;
        c.diagonalMm = this.diagonalMm;
        c.armDxMm = this.armDxMm;
        c.armDyMm = this.armDyMm;
        c.auwGrams = this.auwGrams;
        c.motorWeightGrams = this.motorWeightGrams;
        c.hasActionCam = this.hasActionCam;
        c.camWeightGrams = this.camWeightGrams;
        c.batteryPosition = this.batteryPosition;
        c.cogOffsetX = this.cogOffsetX;
        c.cogOffsetY = this.cogOffsetY;
        c.cogOffsetZ = this.cogOffsetZ;
        c.batteryWeightGrams = this.batteryWeightGrams;
        c.batteryOffsetYMm = this.batteryOffsetYMm;
        c.batteryOffsetZMm = this.batteryOffsetZMm;
        c.camOffsetZMm = this.camOffsetZMm;
        c.batteryCells = this.batteryCells;
        c.batteryMah = this.batteryMah;
        c.batteryC = this.batteryC;
        c.motorStator = this.motorStator;
        c.motorKv = this.motorKv;
        c.propDiameterInch = this.propDiameterInch;
        c.propPitch = this.propPitch;
        c.propBlades = this.propBlades;
        c.firmware = this.firmware;
        c.loopFreqHz = this.loopFreqHz;
        c.flightStyle = this.flightStyle;
        c.flightFeel = this.flightFeel != null ? this.flightFeel.copy() : FlightFeelProfile.fromPreset(this.flightStyle);
        c.calculatedPid = this.calculatedPid;
        c.initialBackup = this.initialBackup;
        c.parameterOverrides = this.parameterOverrides != null
                ? new LinkedHashMap<>(this.parameterOverrides) : new LinkedHashMap<>();
        c.systemIdParams = this.systemIdParams != null
                ? new LinkedHashMap<>(this.systemIdParams) : new LinkedHashMap<>();
        c.lastDiffText = this.lastDiffText;
        c.lastBlackboxPath = this.lastBlackboxPath;
        c.linkedBlackboxPath = this.linkedBlackboxPath;
        return c;
    }

    // --- Identity ---
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public FrameType getFrameType() { return frameType; }
    public void setFrameType(FrameType frameType) { this.frameType = frameType; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    // --- Geometry ---
    public double getDiagonalMm() { return diagonalMm; }
    public void setDiagonalMm(double diagonalMm) { this.diagonalMm = diagonalMm; }

    public double getArmDxMm() { return armDxMm; }
    public void setArmDxMm(double armDxMm) { this.armDxMm = armDxMm; }

    public double getArmDyMm() { return armDyMm; }
    public void setArmDyMm(double armDyMm) { this.armDyMm = armDyMm; }

    public double getAuwGrams() { return auwGrams; }
    public void setAuwGrams(double auwGrams) { this.auwGrams = auwGrams; }

    public double getMotorWeightGrams() { return motorWeightGrams; }
    public void setMotorWeightGrams(double motorWeightGrams) { this.motorWeightGrams = motorWeightGrams; }

    public boolean isHasActionCam() { return hasActionCam; }
    public void setHasActionCam(boolean hasActionCam) { this.hasActionCam = hasActionCam; }

    public double getCamWeightGrams() { return camWeightGrams; }
    public void setCamWeightGrams(double camWeightGrams) { this.camWeightGrams = camWeightGrams; }

    public BatteryPosition getBatteryPosition() { return batteryPosition; }
    public void setBatteryPosition(BatteryPosition batteryPosition) { this.batteryPosition = batteryPosition; }

    public double getCogOffsetX() { return cogOffsetX; }
    public void setCogOffsetX(double cogOffsetX) { this.cogOffsetX = cogOffsetX; }

    public double getCogOffsetY() { return cogOffsetY; }
    public void setCogOffsetY(double cogOffsetY) { this.cogOffsetY = cogOffsetY; }

    public double getCogOffsetZ() { return cogOffsetZ; }
    public void setCogOffsetZ(double cogOffsetZ) { this.cogOffsetZ = cogOffsetZ; }

    public double getBatteryWeightGrams() { return batteryWeightGrams; }
    public void setBatteryWeightGrams(double batteryWeightGrams) { this.batteryWeightGrams = batteryWeightGrams; }

    public double getBatteryOffsetYMm() { return batteryOffsetYMm; }
    public void setBatteryOffsetYMm(double batteryOffsetYMm) { this.batteryOffsetYMm = batteryOffsetYMm; }

    public double getBatteryOffsetZMm() {
        if (batteryOffsetZMm == null) {
            return batteryPosition == BatteryPosition.BOTTOM ? -20.0 : 20.0;
        }
        return batteryOffsetZMm;
    }
    public void setBatteryOffsetZMm(Double batteryOffsetZMm) { this.batteryOffsetZMm = batteryOffsetZMm; }

    public double getCamOffsetZMm() {
        if (camOffsetZMm == null) {
            return hasActionCam ? 25.0 : 0.0;
        }
        return camOffsetZMm;
    }
    public void setCamOffsetZMm(Double camOffsetZMm) { this.camOffsetZMm = camOffsetZMm; }

    // --- Power & Thrust ---
    public int getBatteryCells() { return batteryCells; }
    public void setBatteryCells(int batteryCells) { this.batteryCells = batteryCells; }

    public int getBatteryMah() { return batteryMah; }
    public void setBatteryMah(int batteryMah) { this.batteryMah = batteryMah; }

    public int getBatteryC() { return batteryC; }
    public void setBatteryC(int batteryC) { this.batteryC = batteryC; }

    public String getMotorStator() { return motorStator; }
    public void setMotorStator(String motorStator) { this.motorStator = motorStator; }

    public int getMotorKv() { return motorKv; }
    public void setMotorKv(int motorKv) { this.motorKv = motorKv; }

    public double getPropDiameterInch() { return propDiameterInch; }
    public void setPropDiameterInch(double propDiameterInch) { this.propDiameterInch = propDiameterInch; }

    public double getPropPitch() { return propPitch; }
    public void setPropPitch(double propPitch) { this.propPitch = propPitch; }

    public int getPropBlades() { return propBlades; }
    public void setPropBlades(int propBlades) { this.propBlades = propBlades; }

    // --- Controller & Target ---
    public Firmware getFirmware() { return firmware; }
    public void setFirmware(Firmware firmware) { this.firmware = firmware; }

    public int getLoopFreqHz() { return loopFreqHz; }
    public void setLoopFreqHz(int loopFreqHz) { this.loopFreqHz = loopFreqHz; }

    public FlightStyle getFlightStyle() { return flightStyle; }
    public void setFlightStyle(FlightStyle flightStyle) { this.flightStyle = flightStyle; }

    public FlightFeelProfile getFlightFeel() {
        if (flightFeel == null) {
            flightFeel = FlightFeelProfile.fromPreset(flightStyle != null ? flightStyle : FlightStyle.FREESTYLE);
        }
        return flightFeel;
    }
    public void setFlightFeel(FlightFeelProfile flightFeel) { this.flightFeel = flightFeel; }

    // --- Calculated PID & future stage placeholders ---
    public PidResult getCalculatedPid() { return calculatedPid; }
    public void setCalculatedPid(PidResult calculatedPid) { this.calculatedPid = calculatedPid; }

    public FcBackupSnapshot getInitialBackup() { return initialBackup; }
    public void setInitialBackup(FcBackupSnapshot initialBackup) { this.initialBackup = initialBackup; }

    public String getLinkedBlackboxPath() { return linkedBlackboxPath; }
    public void setLinkedBlackboxPath(String linkedBlackboxPath) { this.linkedBlackboxPath = linkedBlackboxPath; }

    public Map<String, Double> getParameterOverrides() {
        if (parameterOverrides == null) parameterOverrides = new LinkedHashMap<>();
        return parameterOverrides;
    }
    public void setParameterOverrides(Map<String, Double> parameterOverrides) {
        this.parameterOverrides = parameterOverrides != null ? parameterOverrides : new LinkedHashMap<>();
    }

    public Map<String, Double> getSystemIdParams() {
        if (systemIdParams == null) systemIdParams = new LinkedHashMap<>();
        return systemIdParams;
    }
    public void setSystemIdParams(Map<String, Double> systemIdParams) {
        this.systemIdParams = systemIdParams != null ? systemIdParams : new LinkedHashMap<>();
    }

    public String getLastDiffText() { return lastDiffText; }
    public void setLastDiffText(String lastDiffText) { this.lastDiffText = lastDiffText; }

    public String getLastBlackboxPath() { return lastBlackboxPath; }
    public void setLastBlackboxPath(String lastBlackboxPath) { this.lastBlackboxPath = lastBlackboxPath; }

    // --- Computed display helpers ---
    @JsonIgnore
    public String getPropSummary() {
        return formatNum(propDiameterInch) + "x" + formatNum(propPitch) + "x" + propBlades;
    }

    @JsonIgnore
    public String getSidebarMeta() {
        String ft = frameType != null ? frameType.getDisplayName() : "-";
        return ft + " · " + batteryCells + "S · " + (motorStator != null ? motorStator : "-");
    }

    public static String formatNum(double value) {
        if (value == Math.rint(value)) {
            return String.format("%.0f", value);
        }
        return String.valueOf(value);
    }
}
