package com.alientune.engine;

import com.alientune.model.DroneProfile;
import com.alientune.model.FrameType;

/**
 * Estimates Roll (Ixx), Pitch (Iyy), and Yaw (Izz) moments of inertia (kg·m²)
 * including vertical (Z-axis) Parallel-Axis (Steiner) Theorem contributions
 * from the battery and action camera.
 */
public final class InertiaCalculator {

    public record InertiaResult(double ixxKgM2, double iyyKgM2, double izzKgM2) {}

    private InertiaCalculator() {}

    public static InertiaResult calculate(DroneProfile profile) {
        double batWeightG = profile.getBatteryWeightGrams() > 0
                ? profile.getBatteryWeightGrams()
                : CogCalculator.estimateBatteryWeightGrams(profile.getBatteryCells(), profile.getBatteryMah());
        return calculate(
                profile.getFrameType(),
                profile.getArmDxMm(),
                profile.getArmDyMm(),
                profile.getAuwGrams(),
                profile.getMotorWeightGrams(),
                profile.isHasActionCam(),
                profile.getCamWeightGrams(),
                batWeightG,
                profile.getBatteryOffsetYMm(),
                profile.getBatteryOffsetZMm(),
                profile.getCamOffsetZMm()
        );
    }

    public static InertiaResult calculate(
            FrameType frameType,
            double armDxMm,
            double armDyMm,
            double auwGrams,
            double motorWeightGrams,
            boolean hasActionCam,
            double camWeightGrams,
            double batteryWeightGrams,
            double batteryOffsetYMm,
            double batteryOffsetZMm,
            double camOffsetZMm
    ) {
        FrameType safeFrame = frameType != null ? frameType : FrameType.TRUE_X;
        double safeDxM = Math.max(60.0, armDxMm) / 1000.0;
        double safeDyM = Math.max(60.0, armDyMm) / 1000.0;
        double rx = safeDxM / 2.0; // lateral half-span (m)
        double ry = safeDyM / 2.0; // longitudinal half-span (m)

        double mMotorKg = Math.max(5.0, motorWeightGrams) / 1000.0;
        double mBatKg = Math.max(0.01, batteryWeightGrams / 1000.0);
        double mCamKg = (hasActionCam ? Math.max(0.0, camWeightGrams) : 0.0) / 1000.0;
        double mAuwKg = Math.max(0.12, auwGrams / 1000.0);
        double mCoreKg = Math.max(0.05, mAuwKg - (4.0 * mMotorKg) - mCamKg - mBatKg);

        // Component coordinates in meters (x = 0 centerline for battery & cam)
        double yBat = batteryOffsetYMm / 1000.0;
        double zBat = batteryOffsetZMm / 1000.0;
        double yCam = safeDyM * 0.45;
        double zCam = camOffsetZMm / 1000.0;

        // 1. Contribution of 4 motors (point masses at ±rx, ±ry, z = 0)
        double ixxMotors = 4.0 * mMotorKg * (rx * rx); // Roll axis = front-to-back (Y), distance = rx
        double iyyMotors = 4.0 * mMotorKg * (ry * ry); // Pitch axis = left-to-right (X), distance = ry
        double izzMotors = 4.0 * mMotorKg * (rx * rx + ry * ry);

        // 2. Parallel-Axis (Steiner) Theorem for Battery & Action Camera
        //    Roll (Ixx):  m * z^2       (since x = 0, small self-inertia added)
        //    Pitch (Iyy): m * (y^2 + z^2)
        //    Yaw (Izz):   m * y^2       (horizontal distance from Z axis)
        double camHalfW = 0.032;
        double batHalfW = 0.018;
        double ixxBat = mBatKg * (zBat * zBat) + (mBatKg * batHalfW * batHalfW) / 3.0;
        double iyyBat = mBatKg * (yBat * yBat + zBat * zBat);
        double izzBat = mBatKg * (yBat * yBat + (batHalfW * batHalfW) / 3.0);

        double ixxCam = mCamKg * (zCam * zCam) + (mCamKg * camHalfW * camHalfW) / 3.0;
        double iyyCam = mCamKg * (yCam * yCam + zCam * zCam);
        double izzCam = mCamKg * (yCam * yCam + (camHalfW * camHalfW) / 3.0);

        // 3. Central frame & electronics cuboid
        double coreWidth = Math.max(0.04, safeDxM * 0.24);
        double coreLength = Math.max(0.07, safeDyM * 0.56);
        double ixxCore = (mCoreKg / 12.0) * (coreWidth * coreWidth);
        double iyyCore = (mCoreKg / 12.0) * (coreLength * coreLength);
        double izzCore = (mCoreKg / 12.0) * (coreWidth * coreWidth + coreLength * coreLength);

        // 4. Frame geometry modifier
        double frameFactor = switch (safeFrame) {
            case CINEWHOOP -> 1.24;
            case H_QUAD -> 1.10;
            case WIDE_X -> 1.04;
            case LONG_RANGE -> 1.06;
            case STRETCHED_X, TRUE_X -> 1.00;
        };

        double ixx = (ixxMotors + ixxBat + ixxCam + ixxCore) * frameFactor;
        double iyy = (iyyMotors + iyyBat + iyyCam + iyyCore) * frameFactor;
        double izz = (izzMotors + izzBat + izzCam + izzCore) * frameFactor;

        return new InertiaResult(
                Math.max(0.00025, ixx),
                Math.max(0.00025, iyy),
                Math.max(0.00040, izz)
        );
    }
}
