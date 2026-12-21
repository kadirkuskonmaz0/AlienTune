package com.alientune.engine;

import com.alientune.model.PhysicsParameter;
import com.alientune.model.PidResult;

import java.util.ArrayList;
import java.util.List;

/**
 * Discrete-time (2 kHz, dt=0.0005 s, 0.5 s = 1000 steps) single-axis
 * Step Response Simulator with real PID loop, PT1 D-term LPF,
 * first-order motor/ESC lag (τ_motor), and rigid-body rotational inertia.
 */
public final class StepResponseSimulator {

    public enum Axis {
        ROLL, PITCH
    }

    public record SimulationPoint(
            double timeMs,
            double setpoint,
            double gyroRate,
            double pOut,
            double iOut,
            double dOut
    ) {}

    public record SimulationResult(
            Axis axis,
            List<SimulationPoint> points,
            double riseTimeMs,
            double overshootPercent,
            double settlingTimeMs
    ) {}

    public static final double DT = 0.0005;       // 2 kHz
    public static final int STEPS = 1000;         // 0.5 s total
    public static final double STEP_START_S = 0.05; // step at 50 ms

    private StepResponseSimulator() {}

    public static SimulationResult simulate(PidResult pid, Axis axis) {
        if (pid == null) {
            return new SimulationResult(axis, List.of(), 0, 0, 0);
        }

        boolean isRoll = (axis == Axis.ROLL);
        double inertia = Math.max(0.00025, isRoll ? pid.getIxxKgM2() : pid.getIyyKgM2());

        // Pull motor time constant from traceable parameter list if available
        double tauMotorMs = 28.0;
        for (PhysicsParameter p : pid.getParameters()) {
            if (PidOptimizer.KEY_TAU_MOTOR.equals(p.getKey())) {
                tauMotorMs = p.getValue();
                break;
            }
        }
        double tauMotorSec = Math.max(0.008, tauMotorMs / 1000.0);

        double pGainInt = isRoll ? pid.getpRoll() : pid.getpPitch();
        double iGainInt = isRoll ? pid.getiRoll() : pid.getiPitch();
        double dGainInt = isRoll ? pid.getdRoll() : pid.getdPitch();
        double ffGainInt = isRoll ? pid.getFfRoll() : pid.getFfPitch();
        double dtermLpfHz = Math.max(45.0, pid.getDtermLpf1Hz());

        // Map Betaflight integer gains to physically scaled closed-loop torque gains
        // Normalized around reference 5" quad inertia (0.0014 kg·m²) so SMOOTH / FREESTYLE / RACE
        // exhibit realistic FPV rise times (20–65 ms) and overshoot behavior (0–15%).
        double inertiaScale = inertia / 0.0014;
        double kp = (pGainInt * 0.0022) * Math.pow(inertiaScale, 0.72);
        double ki = (iGainInt * 0.026) * Math.pow(inertiaScale, 0.65);
        double kd = (dGainInt * 0.000038) * Math.pow(inertiaScale, 0.78);
        double kff = (ffGainInt * 0.0000005) * Math.pow(inertiaScale, 0.55);

        double drag = 0.006 * Math.pow(inertiaScale, 0.60);
        double maxTorque = 12.0 * inertiaScale;
        double antiWindup = 3.5;

        // PT1 D-term low-pass filter coefficient
        double rcD = 1.0 / (2.0 * Math.PI * dtermLpfHz);
        double alphaD = DT / (rcD + DT);

        // First-order motor/ESC lag coefficient
        double alphaMotor = Math.min(1.0, DT / Math.max(DT, tauMotorSec));

        double gyroRate = 0.0;
        double motorTorque = 0.0;
        double integral = 0.0;
        double prevError = 0.0;
        double prevSetpoint = 0.0;
        double filteredDeriv = 0.0;

        List<SimulationPoint> points = new ArrayList<>(STEPS);

        double peak = 0.0;
        double t10Ms = -1.0;
        double t90Ms = -1.0;
        double lastOutside2PctMs = STEP_START_S * 1000.0;

        for (int k = 0; k < STEPS; k++) {
            double tSec = k * DT;
            double tMs = tSec * 1000.0;
            double setpoint = tSec >= STEP_START_S ? 1.0 : 0.0;

            double error = setpoint - gyroRate;
            integral = clamp(integral + error * DT, -antiWindup, antiWindup);

            double rawDeriv = (error - prevError) / DT;
            filteredDeriv += alphaD * (rawDeriv - filteredDeriv);

            double ffDeriv = (setpoint - prevSetpoint) / DT;

            double pOut = kp * error;
            double iOut = ki * integral;
            double dOut = kd * filteredDeriv;
            double ffOut = kff * ffDeriv;

            double u = clamp(pOut + iOut + dOut + ffOut, -maxTorque, maxTorque);

            // Motor/ESC 1st-order delay
            motorTorque += alphaMotor * (u - motorTorque);

            // Rigid-body rotational acceleration & rate integration
            double gyroAccel = (motorTorque - drag * gyroRate) / inertia;
            gyroRate += gyroAccel * DT;

            prevError = error;
            prevSetpoint = setpoint;

            // Normalize P/I/D component display roughly to [-1..1.5] overlay scale
            double normScale = Math.max(0.25, kp);
            points.add(new SimulationPoint(
                    tMs,
                    setpoint,
                    gyroRate,
                    pOut / normScale,
                    iOut / normScale,
                    dOut / normScale
            ));

            if (tSec >= STEP_START_S) {
                if (gyroRate > peak) peak = gyroRate;
                if (t10Ms < 0 && gyroRate >= 0.10) t10Ms = tMs;
                if (t90Ms < 0 && gyroRate >= 0.90) t90Ms = tMs;
                if (Math.abs(gyroRate - 1.0) > 0.02) {
                    lastOutside2PctMs = tMs;
                }
            }
        }

        double riseTimeMs = (t10Ms >= 0 && t90Ms > t10Ms) ? (t90Ms - t10Ms) : 0.0;
        double overshootPct = Math.max(0.0, (peak - 1.0) * 100.0);
        double settlingTimeMs = Math.max(0.0, lastOutside2PctMs - (STEP_START_S * 1000.0));

        return new SimulationResult(axis, points, riseTimeMs, overshootPct, settlingTimeMs);
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
