package com.alientune.engine;

import com.alientune.model.DroneProfile;
import com.alientune.model.FlightStyle;

/**
 * Models actuator time constant (τ_motor), ESC refresh lag, and LPF filter phase delay (e^-Ls),
 * then computes SIMC (Skogestad Internal Model Control) tuning multipliers constrained
 * by target phase margin (°).
 */
public final class DelayAndPhaseMarginModel {

    public record DelayResult(
            double motorTimeConstMs,     // τ_motor (ms)
            double escDelayMs,           // ESC / DShot refresh lag (ms)
            double filterDelayMs,        // Gyro + D-term LPF phase lag (ms)
            double totalDelayMs,         // L = effective dead-time + lag (ms)
            double targetPhaseMarginDeg, // target PM (°)
            double naturalFreqRadS,      // ω_n (rad/s)
            double simcGainFactor        // dimensionless scaling from SIMC / PM constraint
    ) {}

    private DelayAndPhaseMarginModel() {}

    public static double estimateMotorTimeConstMs(DroneProfile profile) {
        double propDia = Math.max(2.0, profile.getPropDiameterInch());
        double blades = Math.max(2, profile.getPropBlades());
        // Empirical scaling: 3" ~20ms, 5" ~26-29ms, 7" ~38-42ms
        double tau = 14.0 + (propDia * 2.45) + ((blades - 2) * 1.8);
        return Math.max(15.0, Math.min(55.0, tau));
    }

    public static double targetPhaseMarginDeg(FlightStyle style) {
        if (style == null) return 50.0;
        return switch (style) {
            case SMOOTH -> 58.0;     // 55°-60°
            case FREESTYLE -> 50.0;  // 48°-52°
            case RACE -> 44.0;       // 42°-46°
        };
    }

    public static DelayResult compute(
            double motorTimeConstMs,
            double loopFreqHz,
            double gyroLpf1Hz,
            double dtermLpf1Hz,
            double targetPhaseMarginDeg
    ) {
        double safeTauMs = Math.max(8.0, Math.min(80.0, motorTimeConstMs));
        double safeLoopHz = Math.max(250.0, loopFreqHz);
        double safeGyroHz = Math.max(60.0, gyroLpf1Hz);
        double safeDtermHz = Math.max(40.0, dtermLpf1Hz);
        double safePmDeg = Math.max(30.0, Math.min(75.0, targetPhaseMarginDeg));

        // 1. ESC + loop refresh delay (~1.5 loop cycles)
        double escDelayMs = Math.max(0.25, (1.5 / safeLoopHz) * 1000.0);

        // 2. First-order / PT1 LPF group delay approximation: td ≈ 1 / (2π * f_c)
        double gyroLagMs = (1.0 / (2.0 * Math.PI * safeGyroHz)) * 1000.0;
        double dtermLagMs = 0.55 * (1.0 / (2.0 * Math.PI * safeDtermHz)) * 1000.0;
        double filterDelayMs = gyroLagMs + dtermLagMs;

        // 3. Total effective delay L (ms)
        double totalDelayMs = escDelayMs + filterDelayMs;

        // 4. SIMC / Phase Margin target crossover & natural frequency (rad/s)
        double pmRad = Math.toRadians(safePmDeg);
        // Available phase budget at crossover: ω_c * L ≈ (π/2 - φ_m)
        double totalDelaySec = totalDelayMs / 1000.0;
        double tauSec = safeTauMs / 1000.0;

        double maxOmegaByDelay = Math.max(8.0, ((Math.PI / 2.0) - pmRad) / Math.max(0.001, totalDelaySec));
        double targetTauClosed = Math.max(tauSec * 0.55, 1.5 * totalDelaySec);
        double omegaN = Math.max(12.0, Math.min(65.0, Math.min(maxOmegaByDelay * 0.45, 1.0 / targetTauClosed)));

        // SIMC proportional scaling normalized around nominal freestyle (PM=50°, L≈2.4ms, τ≈28ms)
        double simcGain = (tauSec / (targetTauClosed + totalDelaySec)) / 1.15;
        simcGain = Math.max(0.62, Math.min(1.42, simcGain));

        return new DelayResult(safeTauMs, escDelayMs, filterDelayMs, totalDelayMs, safePmDeg, omegaN, simcGain);
    }
}
