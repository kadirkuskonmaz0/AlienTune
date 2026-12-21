package com.alientune.engine;

/**
 * First-order ARX Least Squares System Identification on real Blackbox telemetry:
 *     y[k] = a * y[k-1] + b * u[k-1]
 * where u[k] = axisP[k] + axisI[k] + axisD[k] (total PID output)
 * and   y[k] = gyroADC[k] (measured angular velocity).
 *
 * Estimates real plant gain (K_plant) and effective actuator time constant (τ_motor, ms).
 */
public final class SystemIdentifier {

    public record SystemIdResult(
            boolean valid,
            double estimatedKPlant,
            double estimatedMotorTimeConstMs,
            double rSquared,
            int samplesUsed,
            String summary
    ) {}

    private SystemIdentifier() {}

    public static SystemIdResult identify(BlackboxData data) {
        if (data == null || !data.hasPidAxisData()) {
            return new SystemIdResult(false, 0, 0, 0, 0,
                    "CSV içinde axisP/axisI/axisD sütunları bulunamadı; System ID atlandı.");
        }

        double[] y = data.rollGyro();
        double[] u = new double[data.totalSamples()];
        double[] p = data.rollAxisP();
        double[] i = data.rollAxisI();
        double[] d = data.rollAxisD();

        int n = Math.min(y.length, Math.min(p.length, Math.min(i.length, d.length)));
        if (n < 120) {
            return new SystemIdResult(false, 0, 0, 0, n, "System ID için yeterli örnek yok.");
        }

        for (int k = 0; k < n; k++) {
            u[k] = p[k] + i[k] + d[k];
        }

        // Normal equations for 2-parameter ridge-regularized least squares:
        // [sYY  sYU] [a] = [sYY1]
        // [sYU  sUU] [b]   [sUY1]
        double sYY = 1e-6, sYU = 0.0, sUU = 1e-6;
        double sYY1 = 0.0, sUY1 = 0.0;
        double sumY = 0.0;
        int used = 0;

        for (int k = 1; k < n; k++) {
            double yPrev = y[k - 1];
            double uPrev = u[k - 1];
            double yCurr = y[k];
            if (!Double.isFinite(yPrev) || !Double.isFinite(uPrev) || !Double.isFinite(yCurr)) continue;

            sYY += yPrev * yPrev;
            sYU += yPrev * uPrev;
            sUU += uPrev * uPrev;
            sYY1 += yPrev * yCurr;
            sUY1 += uPrev * yCurr;
            sumY += yCurr;
            used++;
        }

        double det = sYY * sUU - sYU * sYU;
        if (Math.abs(det) < 1e-9 || used < 100) {
            return new SystemIdResult(false, 0, 0, 0, used,
                    "Veri uyarımı (excitation) yetersiz; ARX regresyonu yakınsamadı.");
        }

        double a = (sUU * sYY1 - sYU * sUY1) / det;
        double b = (-sYU * sYY1 + sYY * sUY1) / det;

        // Compute R² fit quality
        double meanY = sumY / used;
        double ssRes = 0.0, ssTot = 1e-6;
        for (int k = 1; k < n; k++) {
            double pred = a * y[k - 1] + b * u[k - 1];
            double err = y[k] - pred;
            ssRes += err * err;
            double dy = y[k] - meanY;
            ssTot += dy * dy;
        }
        double r2 = Math.max(0.0, Math.min(1.0, 1.0 - (ssRes / ssTot)));

        // Convert discrete ARX pole `a` into continuous time constant τ = -Ts / ln(a)
        double tsSec = 1.0 / Math.max(200.0, data.sampleRateHz());
        double safeA = Math.max(0.75, Math.min(0.999, a));
        double tauMs = (-tsSec / Math.log(safeA)) * 1000.0;
        tauMs = Math.max(12.0, Math.min(60.0, tauMs));

        // Convert discrete gain into normalized plant gain K_plant
        double rawSteadyGain = Math.abs(b) / Math.max(0.005, (1.0 - safeA));
        double normalizedKPlant = Math.max(15.0, Math.min(450.0, rawSteadyGain * 25.0));

        boolean valid = r2 >= 0.40 && Double.isFinite(tauMs) && Double.isFinite(normalizedKPlant);
        String summary = valid
                ? String.format("System ID (ARX, R²=%.2f): K_plant=%.1f, τ_motor=%.1f ms (%d örnek)",
                        r2, normalizedKPlant, tauMs, used)
                : String.format("System ID düşük güvenilirlik (R²=%.2f); teorik model korundu.", r2);

        return new SystemIdResult(valid, normalizedKPlant, tauMs, r2, used, summary);
    }
}
