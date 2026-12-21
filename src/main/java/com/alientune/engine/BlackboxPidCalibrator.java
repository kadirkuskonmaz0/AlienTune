package com.alientune.engine;

import com.alientune.engine.FftAnalyzer.FftResult;
import com.alientune.engine.StepResponseAnalyzer.StepAxisMetrics;
import com.alientune.engine.StepResponseAnalyzer.StepResult;
import com.alientune.model.DroneProfile;
import com.alientune.model.PidResult;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Applies Delta PID & filter corrections to an existing (or freshly calculated theoretical)
 * PidResult using measured FFT noise peaks and Step Response overshoot/rise-time metrics.
 */
public final class BlackboxPidCalibrator {

    public record CalibrationResult(
            PidResult previousPid,
            PidResult calibratedPid,
            List<String> rationales
    ) {}

    private BlackboxPidCalibrator() {}

    public static CalibrationResult calibrate(
            DroneProfile profile,
            FftResult fft,
            StepResult step
    ) {
        PidResult base = profile.getCalculatedPid() != null
                ? copyPid(profile.getCalculatedPid())
                : PidOptimizer.optimize(profile);

        PidResult next = copyPid(base);
        List<String> reasons = new ArrayList<>();

        // 1. Roll Step Response adjustment
        if (step.roll().detectedSteps() > 0) {
            int[] updated = tuneAxis("Roll", base.getpRoll(), base.getdRoll(), base.getFfRoll(), step.roll(), reasons);
            next.setpRoll(updated[0]);
            next.setdRoll(updated[1]);
            next.setdMinRoll(clampInt(Math.round(updated[1] * 0.78), 14, updated[1]));
            next.setFfRoll(updated[2]);
        }

        // 2. Pitch Step Response adjustment
        if (step.pitch().detectedSteps() > 0) {
            int[] updated = tuneAxis("Pitch", base.getpPitch(), base.getdPitch(), base.getFfPitch(), step.pitch(), reasons);
            next.setpPitch(updated[0]);
            next.setdPitch(updated[1]);
            next.setdMinPitch(clampInt(Math.round(updated[1] * 0.78), 15, updated[1]));
            next.setFfPitch(updated[2]);
        }

        if (!step.hasRealSteps()) {
            reasons.add("Log içinde keskin stick step hareketi bulunamadı; PID kazançları korundu, filtreler FFT verisine göre ayarlandı.");
        }

        // 3. FFT Noise & Filter Adjustment
        int oldGyro1 = base.getGyroLpf1Hz();
        int newGyro1 = fft.recommendedGyroLpf1Hz();
        int newDterm1 = fft.recommendedDtermLpf1Hz();

        if (fft.noiseScore() > 50 || newGyro1 < oldGyro1 - 10) {
            next.setGyroLpf1Hz(Math.min(oldGyro1, newGyro1));
            next.setGyroLpf2Hz(fft.recommendedGyroLpf2Hz());
            next.setDtermLpf1Hz(Math.min(base.getDtermLpf1Hz(), newDterm1));
            next.setDtermLpf2Hz(fft.recommendedDtermLpf2Hz());
            reasons.add(String.format(
                    "Baskın titreşim %.0f Hz (Gürültü Skoru %.0f/100): Gyro LPF1 %d→%d Hz, D-term LPF1 %d→%d Hz düşürüldü.",
                    Math.max(fft.rollPeakHz(), fft.pitchPeakHz()),
                    fft.noiseScore(),
                    oldGyro1, next.getGyroLpf1Hz(),
                    base.getDtermLpf1Hz(), next.getDtermLpf1Hz()
            ));
        } else {
            next.setGyroLpf1Hz(newGyro1);
            next.setGyroLpf2Hz(fft.recommendedGyroLpf2Hz());
            next.setDtermLpf1Hz(newDterm1);
            next.setDtermLpf2Hz(fft.recommendedDtermLpf2Hz());
            reasons.add(String.format(
                    "Temiz spektrum tespit edildi (Gürültü Skoru %.0f/100, Tepe %.0f Hz): Filtreler %d Hz / %d Hz olarak optimize edildi.",
                    fft.noiseScore(),
                    Math.max(fft.rollPeakHz(), fft.pitchPeakHz()),
                    next.getGyroLpf1Hz(),
                    next.getDtermLpf1Hz()
            ));
        }

        next.setFeedbackNote("Blackbox kalibrasyonu uygulandı: " + reasons.get(0));
        next.setCalculatedAt(Instant.now());

        return new CalibrationResult(base, next, reasons);
    }

    private static int[] tuneAxis(String axisName, int p, int d, int ff,
                                  StepAxisMetrics metrics, List<String> reasons) {
        double os = metrics.overshootPercent();
        double rise = metrics.riseTimeMs();

        int newP = p;
        int newD = d;
        int newFf = ff;

        if (os > 8.0) {
            int dPct = os > 16.0 ? 11 : 8;
            int pPct = os > 16.0 ? 6 : 4;
            newD = clampInt(Math.round(d * (1.0 + dPct / 100.0)), 18, 72);
            newP = clampInt(Math.round(p * (1.0 - pPct / 100.0)), 26, 110);
            reasons.add(String.format("%s ekseninde %%%.1f overshoot tespit edildi: D +%d%% artırıldı (%d→%d), P -%d%% düşürüldü (%d→%d).",
                    axisName, os, dPct, d, newD, pPct, p, newP));
        } else if (rise > 60.0 && os < 3.0) {
            newP = clampInt(Math.round(p * 1.06), 26, 110);
            newFf = clampInt(Math.round(ff * 1.05), 35, 190);
            reasons.add(String.format("%s tepkisi yavaş (Rise Time %.0f ms, overshoot %%%.1f): P +6%% (%d→%d) ve FF +5%% (%d→%d) artırıldı.",
                    axisName, rise, os, p, newP, ff, newFf));
        } else {
            reasons.add(String.format("%s ekseni dengeli (Overshoot %%%.1f, Rise Time %.0f ms): Büyük kazanç değişikliği gerekmedi.",
                    axisName, os, rise));
        }

        return new int[]{newP, newD, newFf};
    }

    private static PidResult copyPid(PidResult src) {
        PidResult c = new PidResult();
        c.setIxxKgM2(src.getIxxKgM2());
        c.setIyyKgM2(src.getIyyKgM2());
        c.setIzzKgM2(src.getIzzKgM2());
        c.setTotalMaxThrustGrams(src.getTotalMaxThrustGrams());
        c.setTwr(src.getTwr());
        c.setEstimatedHoverThrottlePercent(src.getEstimatedHoverThrottlePercent());
        c.setDampingRatioZeta(src.getDampingRatioZeta());

        c.setpRoll(src.getpRoll());
        c.setiRoll(src.getiRoll());
        c.setdRoll(src.getdRoll());
        c.setdMinRoll(src.getdMinRoll());
        c.setFfRoll(src.getFfRoll());

        c.setpPitch(src.getpPitch());
        c.setiPitch(src.getiPitch());
        c.setdPitch(src.getdPitch());
        c.setdMinPitch(src.getdMinPitch());
        c.setFfPitch(src.getFfPitch());

        c.setpYaw(src.getpYaw());
        c.setiYaw(src.getiYaw());
        c.setdYaw(src.getdYaw());
        c.setdMinYaw(src.getdMinYaw());
        c.setFfYaw(src.getFfYaw());

        c.setGyroLpf1Hz(src.getGyroLpf1Hz());
        c.setGyroLpf2Hz(src.getGyroLpf2Hz());
        c.setDtermLpf1Hz(src.getDtermLpf1Hz());
        c.setDtermLpf2Hz(src.getDtermLpf2Hz());

        c.setFeedbackNote(src.getFeedbackNote());
        c.setCalculatedAt(src.getCalculatedAt());
        return c;
    }

    private static int clampInt(long val, int min, int max) {
        return (int) Math.max(min, Math.min(max, val));
    }
}
