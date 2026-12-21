package com.alientune.engine;

import com.alientune.engine.InertiaCalculator.InertiaResult;
import com.alientune.engine.ThrustEstimator.ThrustResult;
import com.alientune.model.DroneProfile;

/**
 * Linearizes the nonlinear quadcopter thrust curve F = kf * ω² around the hover
 * operating point ω_hover to obtain dF/dω and linearized plant gain K_plant.
 */
public final class PlantLinearizer {

    public record LinearizedPlant(
            double kfPerMotor,           // N / (rad/s)^2
            double hoverOmegaRadS,       // rad/s at hover
            double dFdOmegaAtHover,      // N / (rad/s)
            double kPlantRoll,           // linearized torque-to-accel gain
            double kPlantPitch
    ) {}

    private static final double GRAVITY = 9.80665;

    private PlantLinearizer() {}

    public static LinearizedPlant linearize(DroneProfile profile, InertiaResult inertia, ThrustResult thrust) {
        double vLoad = Math.max(3.5, profile.getBatteryCells() * 3.85);
        double maxRpm = Math.max(3000.0, profile.getMotorKv() * vLoad * 0.74);
        double maxOmegaRadS = (maxRpm * 2.0 * Math.PI) / 60.0;

        // Single-motor max static thrust in Newtons
        double maxForceN = Math.max(0.5, (thrust.singleMotorThrustGrams() / 1000.0) * GRAVITY);

        // Quadratic thrust constant: F = kf * ω^2
        double kf = maxForceN / (maxOmegaRadS * maxOmegaRadS);

        // Hover force per motor: (m * g) / 4
        double totalWeightN = Math.max(0.8, (profile.getAuwGrams() / 1000.0) * GRAVITY);
        double hoverForcePerMotorN = totalWeightN / 4.0;
        double hoverOmega = Math.sqrt(hoverForcePerMotorN / kf);

        // Linearized thrust slope at hover: dF/dω = 2 * kf * ω_hover
        double dFdOmega = 2.0 * kf * hoverOmega;

        // Lever arms (m)
        double rx = Math.max(0.03, (profile.getArmDxMm() / 2.0) / 1000.0);
        double ry = Math.max(0.03, (profile.getArmDyMm() / 2.0) / 1000.0);

        // Linearized angular acceleration gain (per unit motor command):
        // K_plant = (4 * dF/dω * r) / (I * scaleNorm)
        double kPlantRoll = (4.0 * dFdOmega * rx) / Math.max(0.0002, inertia.ixxKgM2());
        double kPlantPitch = (4.0 * dFdOmega * ry) / Math.max(0.0002, inertia.iyyKgM2());

        return new LinearizedPlant(kf, hoverOmega, dFdOmega, kPlantRoll, kPlantPitch);
    }
}
