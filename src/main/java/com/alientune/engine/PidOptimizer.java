package com.alientune.engine;

import com.alientune.engine.DelayAndPhaseMarginModel.DelayResult;
import com.alientune.engine.InertiaCalculator.InertiaResult;
import com.alientune.engine.PlantLinearizer.LinearizedPlant;
import com.alientune.engine.ThrustEstimator.ThrustResult;
import com.alientune.model.DroneProfile;
import com.alientune.model.FlightFeelProfile;
import com.alientune.model.FlightStyle;
import com.alientune.model.FrameType;
import com.alientune.model.PhysicsParameter;
import com.alientune.model.PhysicsParameter.Source;
import com.alientune.model.PidResult;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Advanced Stage 5.1 PID Optimizer combining:
 *  - Linearized hover plant gain (PlantLinearizer: F = kf * ω²)
 *  - Actuator & LPF phase delay with SIMC / Phase Margin constraints
 *  - Traceable PhysicsParameters (OVERRIDE > BLACKBOX_SYSTEM_ID > THEORETICAL/USER_INPUT)
 *  - Official Betaflight internal PID scaling constants (BetaflightScaler)
 */
public final class PidOptimizer {

    // Parameter keys shared with ExtendedParamsDrawer & DroneProfile.parameterOverrides
    public static final String KEY_IXX = "inertiaRoll";
    public static final String KEY_IYY = "inertiaPitch";
    public static final String KEY_MASS = "effectiveMass";
    public static final String KEY_BAT_Z = "batteryOffsetZMm";
    public static final String KEY_COG_Z = "cogOffsetZMm";
    public static final String KEY_TAU_MOTOR = "motorTimeConstMs";
    public static final String KEY_TOTAL_DELAY = "totalDelayMs";
    public static final String KEY_PHASE_MARGIN = "phaseMarginDeg";
    public static final String KEY_LPF_HZ = "lpfCutoffHz";
    public static final String KEY_HOVER_OMEGA = "hoverOmegaRadS";
    public static final String KEY_K_PLANT = "kPlant";
    public static final String KEY_OMEGA_N = "naturalFreqRadS";
    public static final String KEY_ZETA = "dampingRatioZeta";

    private static final double REF_INERTIA = 0.0028;
    private static final double REF_TWR = 7.5;

    private PidOptimizer() {}

    public static PidResult optimize(DroneProfile profile) {
        Map<String, Double> overrides = profile.getParameterOverrides();
        Map<String, Double> sysId = profile.getSystemIdParams();

        FlightStyle style = profile.getFlightStyle() != null ? profile.getFlightStyle() : FlightStyle.FREESTYLE;
        FlightFeelProfile feel = profile.getFlightFeel();
        FrameType frame = profile.getFrameType() != null ? profile.getFrameType() : FrameType.TRUE_X;

        // Continuous Handling Profile (s, d, t, w) mapped to control-theory preferences
        double s = feel.getAggressiveness();   // 0..1 sharpness
        double d = feel.getSmoothness();       // 0..1 damping / smoothness
        double t = feel.getAuthority();        // 0..1 locked-in / I-term authority
        double w = feel.getInfluenceWeight();  // 0..1 blend weight

        double omegaNMultPref = 0.70 + (0.65 * s);     // 0.70x .. 1.35x
        double zetaPref = 0.62 + (0.63 * d);           // 0.62  .. 1.25
        double pmDegPref = 40.0 + (22.0 * d);          // 40°   .. 62°
        double kiScalePref = 0.70 + (0.65 * t);        // 0.70x .. 1.35x
        double ffScalePref = 0.65 + (0.75 * s);        // 0.65x .. 1.40x

        // Blend: finalParam = (1 - w) * baseParam + w * prefParam
        double blendedOmegaMult = (1.0 - w) * 1.0 + (w * omegaNMultPref);
        double blendedZeta = (1.0 - w) * 0.85 + (w * zetaPref);
        double blendedPmDeg = (1.0 - w) * 50.0 + (w * pmDegPref);
        double blendedKiScale = (1.0 - w) * 1.0 + (w * kiScalePref);
        double blendedFfScale = (1.0 - w) * 1.0 + (w * ffScalePref);

        // 1. Theoretical baselines
        InertiaResult baseInertia = InertiaCalculator.calculate(profile);
        ThrustResult thrust = ThrustEstimator.estimate(profile);
        LinearizedPlant basePlant = PlantLinearizer.linearize(profile, baseInertia, thrust);
        double baseTauMs = DelayAndPhaseMarginModel.estimateMotorTimeConstMs(profile);
        double basePmDeg = blendedPmDeg;
        double baseZeta = blendedZeta;

        double diag = Math.max(110.0, profile.getDiagonalMm());
        double sizeScale = clamp(225.0 / diag, 0.62, 1.18);
        double frameFilterMult = switch (frame) {
            case CINEWHOOP -> 0.80;
            case LONG_RANGE -> 0.82;
            case H_QUAD -> 0.94;
            default -> 1.00;
        };
        double styleFilterMult = clamp(0.86 + (0.28 * s) - (0.08 * (d - 0.5)), 0.82, 1.18);
        double baseLpfHz = roundTo5(clamp(250.0 * sizeScale * frameFilterMult * styleFilterMult, 120, 320));

        // 2. Resolve traceable parameters (OVERRIDE > BLACKBOX_SYSTEM_ID > THEORETICAL/USER_INPUT)
        List<PhysicsParameter> params = new ArrayList<>();

        PhysicsParameter pIxx = resolve(KEY_IXX, "Atalet & Kütle", "Roll Atalet Momenti (Ixx)",
                baseInertia.ixxKgM2(), "kg·m²", Source.THEORETICAL, 0.0001, 0.1, overrides, sysId);
        PhysicsParameter pIyy = resolve(KEY_IYY, "Atalet & Kütle", "Pitch Atalet Momenti (Iyy)",
                baseInertia.iyyKgM2(), "kg·m²", Source.THEORETICAL, 0.0001, 0.1, overrides, sysId);
        PhysicsParameter pMass = resolve(KEY_MASS, "Atalet & Kütle", "Efektif Kütle (AUW)",
                profile.getAuwGrams(), "g", Source.USER_INPUT, 50.0, 15000.0, overrides, sysId);
        PhysicsParameter pTau = resolve(KEY_TAU_MOTOR, "Aktüatör & Gecikme", "Motor Zaman Sabiti (τ)",
                baseTauMs, "ms", Source.THEORETICAL, 8.0, 80.0, overrides, sysId);
        PhysicsParameter pPm = resolve(KEY_PHASE_MARGIN, "Aktüatör & Gecikme", "Hedef Faz Marjı",
                basePmDeg, "°", Source.THEORETICAL, 30.0, 75.0, overrides, sysId);
        PhysicsParameter pLpf = resolve(KEY_LPF_HZ, "Aktüatör & Gecikme", "Low-Pass Kesim (Gyro LPF1)",
                baseLpfHz, "Hz", Source.THEORETICAL, 80.0, 400.0, overrides, sysId);

        int gyroLpf1 = roundTo5(pLpf.getValue());
        int dtermLpf1 = roundTo5(clamp(gyroLpf1 * 0.46, 65, 170));
        int gyroLpf2 = roundTo5(clamp(gyroLpf1 * 1.85, 220, 500));
        int dtermLpf2 = roundTo5(clamp(dtermLpf1 * 1.30, 90, 220));

        // 3. Delay & SIMC / Phase Margin model
        DelayResult delay = DelayAndPhaseMarginModel.compute(
                pTau.getValue(),
                profile.getLoopFreqHz(),
                gyroLpf1,
                dtermLpf1,
                pPm.getValue()
        );

        PhysicsParameter pDelay = resolve(KEY_TOTAL_DELAY, "Aktüatör & Gecikme", "Toplam Faz Gecikmesi (L)",
                delay.totalDelayMs(), "ms", Source.THEORETICAL, 0.2, 25.0, overrides, sysId);
        PhysicsParameter pHoverOmega = resolve(KEY_HOVER_OMEGA, "Sistem Kazancı & Ölçekleme", "Hover Açısal Hızı (ω_hover)",
                basePlant.hoverOmegaRadS(), "rad/s", Source.THEORETICAL, 100.0, 5000.0, overrides, sysId);
        PhysicsParameter pKPlant = resolve(KEY_K_PLANT, "Sistem Kazancı & Ölçekleme", "Doğrusallaştırılmış Kazanç (K_plant)",
                basePlant.kPlantRoll(), "1/s", Source.THEORETICAL, 0.05, 1000.0, overrides, sysId);
        PhysicsParameter pOmegaN = resolve(KEY_OMEGA_N, "Sistem Kazancı & Ölçekleme", "Doğal Frekans (ω_n)",
                delay.naturalFreqRadS(), "rad/s", Source.THEORETICAL, 8.0, 80.0, overrides, sysId);
        PhysicsParameter pZeta = resolve(KEY_ZETA, "Sistem Kazancı & Ölçekleme", "Sönümleme Oranı (ζ)",
                baseZeta, "", Source.THEORETICAL, 0.4, 1.8, overrides, sysId);

        CogCalculator.CogResult cog = CogCalculator.calculate(profile);
        PhysicsParameter pBatZ = resolve(KEY_BAT_Z, "Atalet & Kütle", "Batarya Dikey Mesafesi (Z)",
                profile.getBatteryOffsetZMm(), "mm", Source.USER_INPUT, -45.0, 45.0, overrides, sysId);
        PhysicsParameter pCogZ = resolve(KEY_COG_Z, "Atalet & Kütle", "Dikey CoG Sapması (Z)",
                cog.cogOffsetZMm(), "mm", Source.THEORETICAL, -45.0, 45.0, overrides, sysId);

        params.add(pIxx);
        params.add(pIyy);
        params.add(pMass);
        params.add(pBatZ);
        params.add(pCogZ);
        params.add(pTau);
        params.add(pDelay);
        params.add(pPm);
        params.add(pLpf);
        params.add(pHoverOmega);
        params.add(pKPlant);
        params.add(pOmegaN);
        params.add(pZeta);

        // 4. Effective ratios including SIMC + PlantLinearizer + Override adjustments
        double effectiveTwr = thrust.totalMaxThrustGrams() / Math.max(50.0, pMass.getValue());
        double effectiveHoverPct = clamp(100.0 * Math.sqrt(1.0 / Math.max(1.1, effectiveTwr)) * 1.06, 12.0, 85.0);
        double ixxRatio = clamp(pIxx.getValue() / REF_INERTIA, 0.45, 3.2);
        double iyyRatio = clamp(pIyy.getValue() / REF_INERTIA, 0.45, 3.2);
        double twrFactor = clamp(REF_TWR / Math.max(1.8, effectiveTwr), 0.72, 1.48);
        double kPlantScale = clamp(Math.pow(1.0 / Math.max(0.05, pKPlant.getValue()), 0.12), 0.78, 1.28);
        double delayRatio = clamp(delay.totalDelayMs() / Math.max(0.4, pDelay.getValue()), 0.75, 1.25);

        double zeta = pZeta.getValue();
        double pmFactor = clamp(50.0 / Math.max(30.0, pPm.getValue()), 0.80, 1.25);

        // Continuous blended scaling from FlightFeelProfile (s, d, t, w)
        double pStyleMult = clamp(blendedOmegaMult, 0.68, 1.38);
        double ffStyleMult = clamp(blendedFfScale, 0.60, 1.45);
        double iStyleMult = clamp(blendedKiScale, 0.68, 1.38);

        // 5. Physical gains -> BetaflightScaler integer CLI values
        double physKpRoll = 45.0 * Math.pow(ixxRatio, 0.28) * Math.pow(twrFactor, 0.32)
                * delay.simcGainFactor() * kPlantScale * delayRatio * pmFactor * pStyleMult;
        int pRoll = BetaflightScaler.toBetaflightP(physKpRoll, gyroLpf1);

        double physKdRoll = pRoll * 0.72 * (zeta / 0.85);
        int dRoll = BetaflightScaler.toBetaflightD(physKdRoll, gyroLpf1);
        if (effectiveTwr < 4.5) dRoll = Math.min(dRoll, 38);
        int dMinRoll = clampInt(Math.round(dRoll * (d >= 0.75 ? 0.90 : 0.78)), 14, dRoll);
        double physKiRoll = 80.0 * Math.pow(ixxRatio, 0.18) * iStyleMult;
        int iRoll = BetaflightScaler.toBetaflightI(physKiRoll);
        int ffRoll = clampInt(Math.round(115.0 * Math.pow(ixxRatio, 0.12) * ffStyleMult), 40, 195);

        double physKpPitch = 47.0 * Math.pow(iyyRatio, 0.28) * Math.pow(twrFactor, 0.32)
                * delay.simcGainFactor() * kPlantScale * delayRatio * pmFactor * pStyleMult;
        int pPitch = BetaflightScaler.toBetaflightP(physKpPitch, gyroLpf1);

        double physKdPitch = pPitch * 0.74 * (zeta / 0.85);
        int dPitch = BetaflightScaler.toBetaflightD(physKdPitch, gyroLpf1);
        if (effectiveTwr < 4.5) dPitch = Math.min(dPitch, 40);
        int dMinPitch = clampInt(Math.round(dPitch * (d >= 0.75 ? 0.90 : 0.78)), 15, dPitch);
        double physKiPitch = 84.0 * Math.pow(iyyRatio, 0.18) * iStyleMult;
        int iPitch = BetaflightScaler.toBetaflightI(physKiPitch);
        int ffPitch = clampInt(Math.round(120.0 * Math.pow(iyyRatio, 0.12) * ffStyleMult), 42, 200);

        int pYaw = clampInt(Math.round(44.0 * Math.pow((ixxRatio + iyyRatio) * 0.5, 0.20) * pStyleMult), 30, 95);
        int iYaw = clampInt(Math.round(88.0 * iStyleMult), 50, 140);
        int ffYaw = clampInt(Math.round(105.0 * ffStyleMult), 35, 175);

        String note = buildFeedbackNote(profile, frame, style, effectiveTwr, pIxx.getValue(), pIyy.getValue(),
                pPm.getValue(), overrides.size(), !sysId.isEmpty());
        if (s >= 0.80 && d <= 0.42 && w >= 0.35) {
            note += " Düşük sönümleme / yüksek keskinlik: salınım ve motor ısınmasına dikkat edin.";
        }

        PidResult result = new PidResult();
        result.setIxxKgM2(pIxx.getValue());
        result.setIyyKgM2(pIyy.getValue());
        result.setIzzKgM2((pIxx.getValue() + pIyy.getValue()) * 1.08);
        result.setTotalMaxThrustGrams(thrust.totalMaxThrustGrams());
        result.setTwr(effectiveTwr);
        result.setEstimatedHoverThrottlePercent(effectiveHoverPct);
        result.setDampingRatioZeta(zeta);

        result.setpRoll(pRoll);
        result.setiRoll(iRoll);
        result.setdRoll(dRoll);
        result.setdMinRoll(dMinRoll);
        result.setFfRoll(ffRoll);

        result.setpPitch(pPitch);
        result.setiPitch(iPitch);
        result.setdPitch(dPitch);
        result.setdMinPitch(dMinPitch);
        result.setFfPitch(ffPitch);

        result.setpYaw(pYaw);
        result.setiYaw(iYaw);
        result.setdYaw(0);
        result.setdMinYaw(0);
        result.setFfYaw(ffYaw);

        result.setGyroLpf1Hz(gyroLpf1);
        result.setGyroLpf2Hz(gyroLpf2);
        result.setDtermLpf1Hz(dtermLpf1);
        result.setDtermLpf2Hz(dtermLpf2);

        result.setParameters(params);
        result.setFeedbackNote(note);
        result.setCalculatedAt(Instant.now());
        return result;
    }

    private static PhysicsParameter resolve(
            String key, String category, String label,
            double theoreticalDefault, String unit, Source baseSource,
            double minValid, double maxValid,
            Map<String, Double> overrides, Map<String, Double> sysId
    ) {
        double effectiveDefault = theoreticalDefault;
        Source effectiveSource = baseSource;

        if (sysId != null && sysId.containsKey(key)) {
            double sVal = sysId.get(key);
            if (Double.isFinite(sVal) && sVal >= minValid && sVal <= maxValid) {
                effectiveDefault = sVal;
                effectiveSource = Source.BLACKBOX_SYSTEM_ID;
            }
        }

        double finalVal = effectiveDefault;
        if (overrides != null && overrides.containsKey(key)) {
            double oVal = overrides.get(key);
            if (Double.isFinite(oVal) && oVal >= minValid && oVal <= maxValid) {
                finalVal = oVal;
                effectiveSource = Source.OVERRIDE;
            }
        }

        return new PhysicsParameter(key, category, label, finalVal, effectiveDefault, unit,
                effectiveSource, minValid, maxValid);
    }

    private static String buildFeedbackNote(
            DroneProfile profile, FrameType frame, FlightStyle style,
            double twr, double ixx, double iyy, double pmDeg,
            int overrideCount, boolean hasSysId
    ) {
        String prefix = overrideCount > 0 ? "[" + overrideCount + " MANUEL OVERRIDE] "
                : (hasSysId ? "[BLACKBOX SYSTEM ID] " : "");
        if (twr < 4.5) {
            return prefix + "Ağır gövde / düşük TWR tespit edildi; motor ısınmasını önlemek için D terimi sınırlandırıldı.";
        }
        if (frame == FrameType.CINEWHOOP) {
            return prefix + String.format("Cinewhoop duct rezonansına karşı LPF düşürüldü (Hedef Faz Marjı %.0f°).", pmDeg);
        }
        if (profile.isHasActionCam() && iyy > ixx * 1.18) {
            return prefix + String.format("Ön aksiyon kamerası Pitch ataletini yükseltti (SIMC Faz Marjı %.0f°).", pmDeg);
        }
        return prefix + String.format("%s profili SIMC + Betaflight ölçeklemesiyle hesaplandı (Faz Marjı %.0f°).",
                style.getDisplayName(), pmDeg);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int clampInt(long value, int min, int max) {
        return (int) Math.max(min, Math.min(max, value));
    }

    private static int roundTo5(double value) {
        return (int) (Math.round(value / 5.0) * 5);
    }
}
