package com.alientune.engine;

import com.alientune.model.DroneProfile;

/**
 * Estimates maximum static thrust, Thrust-to-Weight Ratio (TWR),
 * and approximate hover throttle percentage for multirotor FPV setups.
 */
public final class ThrustEstimator {

    public record ThrustResult(
            double singleMotorThrustGrams,
            double totalMaxThrustGrams,
            double twr,
            double estimatedHoverThrottlePercent
    ) {}

    private ThrustEstimator() {}

    public static ThrustResult estimate(DroneProfile profile) {
        return estimate(
                profile.getBatteryCells(),
                profile.getMotorKv(),
                profile.getPropDiameterInch(),
                profile.getPropPitch(),
                profile.getPropBlades(),
                profile.getAuwGrams()
        );
    }

    public static ThrustResult estimate(
            int batteryCells,
            int motorKv,
            double propDiameterInch,
            double propPitch,
            int propBlades,
            double auwGrams
    ) {
        int safeCells = Math.max(1, batteryCells);
        int safeKv = Math.max(400, motorKv);
        double safeDia = Math.max(1.5, propDiameterInch);
        double safePitch = Math.max(1.0, propPitch);
        int safeBlades = Math.max(2, Math.min(6, propBlades));
        double safeAuw = Math.max(80.0, auwGrams);

        // Loaded battery voltage (~3.85V/cell under heavy throttle)
        double vLoad = safeCells * 3.85;
        // Loaded motor speed in kRPM (~74% efficiency factor under prop load)
        double kRpm = (safeKv * vLoad * 0.74) / 1000.0;

        // Blade solidity modifier (3-blade = 1.0 baseline)
        double bladeFactor = switch (safeBlades) {
            case 2 -> 0.84;
            case 3 -> 1.00;
            case 4 -> 1.12;
            default -> 1.18;
        };

        // Empirical static thrust formula calibrated for typical FPV brushless motors:
        // 5.1x4.3x3 @ 6S 1950KV (~33.3 kRPM) -> ~1450g per motor (~5.8 kg total, ~8.7:1 TWR on 665g)
        // 7.0x3.5x3 @ 6S 1300KV (~22.2 kRPM) -> ~2100g per motor (~8.4 kg total)
        double rawSingleThrust = 0.0064
                * Math.pow(safeDia, 3.65)
                * Math.pow(safePitch, 0.72)
                * bladeFactor
                * Math.pow(kRpm, 1.52);

        double singleMotorThrustGrams = Math.max(120.0, Math.min(4800.0, rawSingleThrust));
        double totalMaxThrustGrams = singleMotorThrustGrams * 4.0;
        double twr = totalMaxThrustGrams / safeAuw;

        // Hover throttle approximation accounting for nonlinear thrust vs throttle curve
        double hoverPct = 100.0 * Math.sqrt(1.0 / Math.max(1.1, twr)) * 1.06;
        hoverPct = Math.max(12.0, Math.min(85.0, hoverPct));

        return new ThrustResult(singleMotorThrustGrams, totalMaxThrustGrams, twr, hoverPct);
    }
}
