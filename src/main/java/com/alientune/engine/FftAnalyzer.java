package com.alientune.engine;

import org.apache.commons.math3.complex.Complex;
import org.apache.commons.math3.transform.DftNormalization;
import org.apache.commons.math3.transform.FastFourierTransformer;
import org.apache.commons.math3.transform.TransformType;

/**
 * Computes Hann-windowed Welch-averaged FFT noise spectrum (Hz) on gyroADC[0..2]
 * using Apache Commons Math FastFourierTransformer.
 * Detects dominant vibration/resonance peaks and recommends filter cutoffs.
 */
public final class FftAnalyzer {

    public record FftResult(
            double[] frequenciesHz,
            double[] rollDb,
            double[] pitchDb,
            double[] yawDb,
            double rollPeakHz,
            double pitchPeakHz,
            double yawPeakHz,
            double peakMagnitudeDb,
            double noiseScore,          // 0..100 relative noise index
            int recommendedGyroLpf1Hz,
            int recommendedGyroLpf2Hz,
            int recommendedDtermLpf1Hz,
            int recommendedDtermLpf2Hz,
            int recommendedNotchHz
    ) {}

    private static final int WINDOW_SIZE = 1024;
    private static final double MIN_NOISE_HZ = 65.0; // ignore low-freq pilot stick maneuvers
    private static final double MAX_PLOT_HZ = 500.0;

    private FftAnalyzer() {}

    public static FftResult analyze(BlackboxData data) {
        double fs = Math.max(200.0, data.sampleRateHz());
        int n = Math.min(WINDOW_SIZE, highestPowerOfTwo(data.totalSamples()));
        n = Math.max(64, n);

        double[] rollSpec = computeWelchSpectrum(data.rollGyro(), n);
        double[] pitchSpec = computeWelchSpectrum(data.pitchGyro(), n);
        double[] yawSpec = computeWelchSpectrum(data.yawGyro(), n);

        int half = n / 2;
        double binHz = fs / n;
        int maxBin = Math.min(half - 1, (int) Math.ceil(MAX_PLOT_HZ / binHz));
        maxBin = Math.max(16, maxBin);

        double[] freqs = new double[maxBin];
        double[] rollDb = new double[maxBin];
        double[] pitchDb = new double[maxBin];
        double[] yawDb = new double[maxBin];

        double maxMag = 1e-6;
        for (int i = 0; i < maxBin; i++) {
            freqs[i] = i * binHz;
            if (freqs[i] >= MIN_NOISE_HZ) {
                maxMag = Math.max(maxMag, rollSpec[i]);
                maxMag = Math.max(maxMag, pitchSpec[i]);
                maxMag = Math.max(maxMag, yawSpec[i]);
            }
        }

        double rollPeakHz = 0, rollPeakVal = -1;
        double pitchPeakHz = 0, pitchPeakVal = -1;
        double yawPeakHz = 0, yawPeakVal = -1;
        double highBandSum = 0;
        int highBandCount = 0;

        for (int i = 0; i < maxBin; i++) {
            rollDb[i] = toNormalizedDb(rollSpec[i], maxMag);
            pitchDb[i] = toNormalizedDb(pitchSpec[i], maxMag);
            yawDb[i] = toNormalizedDb(yawSpec[i], maxMag);

            if (freqs[i] >= MIN_NOISE_HZ) {
                if (rollSpec[i] > rollPeakVal) {
                    rollPeakVal = rollSpec[i];
                    rollPeakHz = freqs[i];
                }
                if (pitchSpec[i] > pitchPeakVal) {
                    pitchPeakVal = pitchSpec[i];
                    pitchPeakHz = freqs[i];
                }
                if (yawSpec[i] > yawPeakVal) {
                    yawPeakVal = yawSpec[i];
                    yawPeakHz = freqs[i];
                }
                if (freqs[i] >= 120.0) {
                    highBandSum += (rollSpec[i] + pitchSpec[i]) * 0.5;
                    highBandCount++;
                }
            }
        }

        double meanHigh = highBandCount > 0 ? highBandSum / highBandCount : 0;
        double noiseRatio = maxMag > 1e-6 ? meanHigh / maxMag : 0;
        double noiseScore = Math.max(5.0, Math.min(98.0, noiseRatio * 140.0));

        // Dominant peak across Roll/Pitch for notch/LPF placement
        double dominantPeakHz = rollPeakVal >= pitchPeakVal ? rollPeakHz : pitchPeakHz;
        int notchHz = roundTo5(clamp(dominantPeakHz, 90, 420));

        int gyroLpf1;
        int dtermLpf1;
        if (dominantPeakHz > 10 && dominantPeakHz < 180) {
            gyroLpf1 = roundTo5(clamp(dominantPeakHz * 1.15, 110, 220));
            dtermLpf1 = roundTo5(clamp(dominantPeakHz * 0.62, 65, 115));
        } else if (noiseScore > 55) {
            gyroLpf1 = roundTo5(clamp(dominantPeakHz * 0.85, 130, 230));
            dtermLpf1 = roundTo5(clamp(dominantPeakHz * 0.48, 70, 115));
        } else {
            gyroLpf1 = roundTo5(clamp(dominantPeakHz * 0.90, 180, 290));
            dtermLpf1 = roundTo5(clamp(dominantPeakHz * 0.50, 90, 150));
        }
        int gyroLpf2 = roundTo5(clamp(gyroLpf1 * 1.85, 220, 500));
        int dtermLpf2 = roundTo5(clamp(dtermLpf1 * 1.30, 95, 220));

        return new FftResult(
                freqs, rollDb, pitchDb, yawDb,
                rollPeakHz, pitchPeakHz, yawPeakHz,
                0.0, noiseScore,
                gyroLpf1, gyroLpf2, dtermLpf1, dtermLpf2, notchHz
        );
    }

    private static double[] computeWelchSpectrum(double[] signal, int windowSize) {
        int half = windowSize / 2;
        double[] accum = new double[half];
        double[] hann = buildHannWindow(windowSize);
        FastFourierTransformer fft = new FastFourierTransformer(DftNormalization.STANDARD);

        int hop = Math.max(1, windowSize / 2); // 50% overlap
        int segments = 0;

        for (int start = 0; start + windowSize <= signal.length; start += hop) {
            // Remove segment DC mean
            double mean = 0.0;
            for (int i = 0; i < windowSize; i++) mean += signal[start + i];
            mean /= windowSize;

            double[] windowed = new double[windowSize];
            for (int i = 0; i < windowSize; i++) {
                windowed[i] = (signal[start + i] - mean) * hann[i];
            }

            Complex[] result = fft.transform(windowed, TransformType.FORWARD);
            for (int i = 0; i < half; i++) {
                accum[i] += result[i].abs();
            }
            segments++;
            if (segments >= 48) break; // fast, low-variance average
        }

        if (segments == 0) {
            double[] padded = new double[windowSize];
            int len = Math.min(signal.length, windowSize);
            for (int i = 0; i < len; i++) padded[i] = signal[i] * hann[i];
            Complex[] result = fft.transform(padded, TransformType.FORWARD);
            for (int i = 0; i < half; i++) accum[i] = result[i].abs();
            segments = 1;
        }

        for (int i = 0; i < half; i++) accum[i] /= segments;
        return accum;
    }

    private static double[] buildHannWindow(int n) {
        double[] w = new double[n];
        for (int i = 0; i < n; i++) {
            w[i] = 0.5 * (1.0 - Math.cos(2.0 * Math.PI * i / (n - 1)));
        }
        return w;
    }

    private static double toNormalizedDb(double mag, double refMax) {
        double ratio = Math.max(1e-4, mag / Math.max(1e-6, refMax));
        double db = 20.0 * Math.log10(ratio);
        return Math.max(-55.0, Math.min(0.0, db));
    }

    private static int highestPowerOfTwo(int n) {
        int p = 1;
        while (p * 2 <= n) p *= 2;
        return p;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int roundTo5(double v) {
        return (int) (Math.round(v / 5.0) * 5);
    }
}
