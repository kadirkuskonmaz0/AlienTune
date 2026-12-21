package com.alientune.model;

/**
 * Traceable engineering parameter used inside the AlienTune physics & PID engine.
 * Tracks origin (USER_INPUT, THEORETICAL, BLACKBOX_SYSTEM_ID, OVERRIDE) and validation bounds.
 */
public class PhysicsParameter {

    public enum Source {
        USER_INPUT("[KULLANICI]"),
        THEORETICAL("[TEORİK]"),
        BLACKBOX_SYSTEM_ID("[BLACKBOX]"),
        OVERRIDE("[MANUEL]");

        private final String badge;

        Source(String badge) {
            this.badge = badge;
        }

        public String getBadge() {
            return badge;
        }
    }

    private String key;
    private String category;
    private String label;
    private double value;
    private double defaultValue;
    private String unit;
    private Source source;
    private double minValid;
    private double maxValid;

    public PhysicsParameter() {}

    public PhysicsParameter(String key, String category, String label,
                            double value, double defaultValue, String unit,
                            Source source, double minValid, double maxValid) {
        this.key = key;
        this.category = category;
        this.label = label;
        this.value = value;
        this.defaultValue = defaultValue;
        this.unit = unit;
        this.source = source;
        this.minValid = minValid;
        this.maxValid = maxValid;
    }

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public double getValue() { return value; }
    public void setValue(double value) { this.value = value; }

    public double getDefaultValue() { return defaultValue; }
    public void setDefaultValue(double defaultValue) { this.defaultValue = defaultValue; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public Source getSource() { return source; }
    public void setSource(Source source) { this.source = source; }

    public double getMinValid() { return minValid; }
    public void setMinValid(double minValid) { this.minValid = minValid; }

    public double getMaxValid() { return maxValid; }
    public void setMaxValid(double maxValid) { this.maxValid = maxValid; }

    public String formatValue() {
        double abs = Math.abs(value);
        if (abs > 0 && abs < 0.01) {
            return String.format("%.5f", value);
        } else if (abs < 10.0) {
            return String.format("%.2f", value);
        }
        return String.format("%.1f", value);
    }
}
