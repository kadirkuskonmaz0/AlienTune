package com.alientune.model;

/**
 * Continuous handling profile (s, d, t, w) controlling how user flight-feel
 * preferences blend with the physical / Blackbox System ID baseline.
 */
public class FlightFeelProfile {
    private double aggressiveness;  // s [0.0 .. 1.0]: response sharpness / ω_n guidance
    private double smoothness;      // d [0.0 .. 1.0]: damping / phase margin guidance
    private double authority;       // t [0.0 .. 1.0]: locked-in / I-term tracking guidance
    private double influenceWeight; // w [0.0 .. 1.0]: 0 = pure physics/blackbox, 1 = max user preference

    public FlightFeelProfile() {
        this(0.65, 0.55, 0.75, 0.65); // FREESTYLE default
    }

    public FlightFeelProfile(double aggressiveness, double smoothness,
                             double authority, double influenceWeight) {
        this.aggressiveness = clamp01(aggressiveness);
        this.smoothness = clamp01(smoothness);
        this.authority = clamp01(authority);
        this.influenceWeight = clamp01(influenceWeight);
    }

    public static FlightFeelProfile fromPreset(FlightStyle style) {
        if (style == null) return new FlightFeelProfile();
        return switch (style) {
            case SMOOTH -> new FlightFeelProfile(0.25, 0.85, 0.55, 0.65);
            case FREESTYLE -> new FlightFeelProfile(0.65, 0.55, 0.75, 0.65);
            case RACE -> new FlightFeelProfile(0.92, 0.35, 0.85, 0.65);
        };
    }

    public FlightFeelProfile copy() {
        return new FlightFeelProfile(aggressiveness, smoothness, authority, influenceWeight);
    }

    public double getAggressiveness() { return aggressiveness; }
    public void setAggressiveness(double aggressiveness) { this.aggressiveness = clamp01(aggressiveness); }

    public double getSmoothness() { return smoothness; }
    public void setSmoothness(double smoothness) { this.smoothness = clamp01(smoothness); }

    public double getAuthority() { return authority; }
    public void setAuthority(double authority) { this.authority = clamp01(authority); }

    public double getInfluenceWeight() { return influenceWeight; }
    public void setInfluenceWeight(double influenceWeight) { this.influenceWeight = clamp01(influenceWeight); }

    private static double clamp01(double v) {
        if (!Double.isFinite(v)) return 0.5;
        return Math.max(0.0, Math.min(1.0, v));
    }
}
