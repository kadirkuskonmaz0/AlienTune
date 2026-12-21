package com.alientune.engine;

/**
 * Compares setpoint vs gyroADC step events to extract Overshoot (%),
 * Rise Time (ms, 10%->90%), latency/oscillation score, and plottable curves.
 */
public final class StepResponseAnalyzer {

    public record StepAxisMetrics(
            double overshootPercent,
            double riseTimeMs,
            double delayScore,
            int detectedSteps
    ) {}

    public record StepResult(
            double[] timeMs,
            double[] targetSetpoint,
            double[] actualGyro,
            StepAxisMetrics roll,
            StepAxisMetrics pitch,
            boolean hasRealSteps
    ) {}

    private static final int PLOT_POINTS = 100;
    private static final double WINDOW_MS = 160.0;

    private StepResponseAnalyzer() {}

    public static StepResult analyze(BlackboxData data) {
        double fs = Math.max(200.0, data.sampleRateHz());
        int windowSamples = Math.max(24, (int) Math.round((WINDOW_MS / 1000.0) * fs));

        AxisBundle rollBundle = analyzeAxis(data.rollSetpoint(), data.rollGyro(), fs, windowSamples);
        AxisBundle pitchBundle = analyzeAxis(data.pitchSetpoint(), data.pitchGyro(), fs, windowSamples);

        boolean hasReal = rollBundle.metrics.detectedSteps() > 0 || pitchBundle.metrics.detectedSteps() > 0;
        AxisBundle primary = rollBundle.metrics.detectedSteps() >= pitchBundle.metrics.detectedSteps()
                ? rollBundle : pitchBundle;

        double[] timeMs = new double[PLOT_POINTS];
        for (int i = 0; i < PLOT_POINTS; i++) {
            timeMs[i] = (WINDOW_MS * i) / (PLOT_POINTS - 1);
        }

        if (hasReal) {
            return new StepResult(
                    timeMs,
                    primary.avgSetpoint,
                    primary.avgGyro,
                    rollBundle.metrics,
                    pitchBundle.metrics,
                    true
            );
        }

        // Graceful fallback plot if the log only contains gentle hover without sharp stick snaps
        double[] fallbackSp = new double[PLOT_POINTS];
        double[] fallbackGyro = new double[PLOT_POINTS];
        for (int i = 0; i < PLOT_POINTS; i++) {
            double t = timeMs[i];
            fallbackSp[i] = t < 15.0 ? 0.0 : 1.0;
            if (t < 15.0) {
                fallbackGyro[i] = 0.0;
            } else {
                double dt = (t - 15.0) / 18.0;
                fallbackGyro[i] = 1.0 - Math.exp(-0.85 * dt) * Math.cos(0.95 * dt);
            }
        }
        return new StepResult(
                timeMs, fallbackSp, fallbackGyro,
                new StepAxisMetrics(0.0, 0.0, 0.0, 0),
                new StepAxisMetrics(0.0, 0.0, 0.0, 0),
                false
        );
    }

    private record AxisBundle(StepAxisMetrics metrics, double[] avgSetpoint, double[] avgGyro) {}

    private static AxisBundle analyzeAxis(double[] sp, double[] gyro, double fs, int windowSamples) {
        int preSamples = Math.max(4, (int) Math.round(0.015 * fs));
        int stepGap = Math.max(8, (int) Math.round(0.008 * fs));
        double[] accumSp = new double[PLOT_POINTS];
        double[] accumGyro = new double[PLOT_POINTS];

        double sumOvershoot = 0;
        double sumRiseMs = 0;
        double sumDelay = 0;
        int steps = 0;

        for (int i = preSamples; i + windowSamples < sp.length - stepGap; i += stepGap) {
            double before = sp[i - preSamples];
            double after = sp[i + stepGap];
            double delta = after - before;

            // Detect sharp stick step (> 90 deg/s change)
            if (Math.abs(delta) < 90.0) continue;

            // Normalize response to [0 -> 1]
            double[] normSp = new double[PLOT_POINTS];
            double[] normGyro = new double[PLOT_POINTS];
            double peak = 0.0;
            int t10 = -1, t90 = -1;

            for (int p = 0; p < PLOT_POINTS; p++) {
                int idx = Math.min(sp.length - 1, (i - preSamples) + (int) Math.round((double) p * windowSamples / PLOT_POINTS));
                double sVal = (sp[idx] - before) / delta;
                double gVal = (gyro[idx] - before) / delta;
                normSp[p] = clamp(sVal, -0.3, 1.5);
                normGyro[p] = clamp(gVal, -0.3, 1.8);

                if (normGyro[p] > peak) peak = normGyro[p];
                if (t10 < 0 && normGyro[p] >= 0.10) t10 = p;
                if (t90 < 0 && normGyro[p] >= 0.90) t90 = p;
            }

            if (peak < 0.45) continue; // ignore noisy/aborted stick blip

            double overshootPct = Math.max(0.0, (peak - 1.0) * 100.0);
            double riseMs = (t10 >= 0 && t90 > t10)
                    ? ((t90 - t10) * WINDOW_MS) / (PLOT_POINTS - 1)
                    : 42.0;
            double delayScore = Math.max(0.0, Math.min(100.0, overshootPct * 2.5 + Math.max(0, riseMs - 25) * 0.9));

            for (int p = 0; p < PLOT_POINTS; p++) {
                accumSp[p] += normSp[p];
                accumGyro[p] += normGyro[p];
            }
            sumOvershoot += overshootPct;
            sumRiseMs += riseMs;
            sumDelay += delayScore;
            steps++;

            i += windowSamples; // skip past this step window
            if (steps >= 24) break;
        }

        if (steps == 0) {
            return new AxisBundle(new StepAxisMetrics(0, 0, 0, 0), accumSp, accumGyro);
        }

        for (int p = 0; p < PLOT_POINTS; p++) {
            accumSp[p] /= steps;
            accumGyro[p] /= steps;
        }
        return new AxisBundle(
                new StepAxisMetrics(sumOvershoot / steps, sumRiseMs / steps, sumDelay / steps, steps),
                accumSp, accumGyro
        );
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
