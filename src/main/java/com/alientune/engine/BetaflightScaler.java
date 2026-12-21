package com.alientune.engine;

/**
 * Converts physical PID gains (Kp, Ki, Kd) into Betaflight integer CLI values
 * using official Betaflight internal scaling constants and gyro LPF lag compensation.
 */
public final class BetaflightScaler {

    // Betaflight firmware internal PID term scaling constants (src/main/flight/pid.c)
    public static final float PTERM_SCALE = 0.032029f;
    public static final float ITERM_SCALE = 0.244381f;
    public static final float DTERM_SCALE = 0.000529f;

    private BetaflightScaler() {}

    /**
     * Converts a physical P gain (normalized rad/s-command scale) to Betaflight CLI integer.
     */
    public static int toBetaflightP(double physicalKp, double gyroLpfHz) {
        double lagComp = lpfCompensation(gyroLpfHz);
        double cli = (physicalKp / (PTERM_SCALE * 31.22)) * lagComp;
        return clampInt(Math.round(cli), 25, 110);
    }

    /**
     * Converts a physical I gain to Betaflight CLI integer.
     */
    public static int toBetaflightI(double physicalKi) {
        double cli = physicalKi / (ITERM_SCALE * 4.092);
        return clampInt(Math.round(cli), 40, 140);
    }

    /**
     * Converts a physical D gain to Betaflight CLI integer.
     */
    public static int toBetaflightD(double physicalKd, double gyroLpfHz) {
        double lagComp = lpfCompensation(gyroLpfHz);
        double cli = (physicalKd / (DTERM_SCALE * 1890.0)) * lagComp;
        return clampInt(Math.round(cli), 16, 72);
    }

    private static double lpfCompensation(double gyroLpfHz) {
        // Slightly lower gain allowed if LPF introduces extra phase lag below 200Hz
        if (gyroLpfHz <= 140) return 0.90;
        if (gyroLpfHz <= 190) return 0.95;
        if (gyroLpfHz >= 280) return 1.03;
        return 1.00;
    }

    private static int clampInt(long value, int min, int max) {
        return (int) Math.max(min, Math.min(max, value));
    }
}
