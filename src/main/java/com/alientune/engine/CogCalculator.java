package com.alientune.engine;

import com.alientune.model.BatteryPosition;
import com.alientune.model.DroneProfile;
import com.alientune.model.FrameType;

/**
 * Computes front-rear (Y-axis) and vertical (Z-axis) Center of Gravity (CoG) offset
 * and recommended battery shift around the geometric thrust plane (0, 0, 0).
 *
 * Sign convention:
 *   +Y = forward (nose),  -Y = backward (rear)
 *   +Z = above thrust plane,  -Z = below thrust plane
 */
public final class CogCalculator {

    public enum BalanceStatus {
        IDEAL("İDEAL DENGE"),
        SLIGHT_SHIFT("HAFİF KAYMA"),
        MAJOR_SHIFT("ÖNEMLİ KAYMA — DENGELENMELİ");

        private final String label;

        BalanceStatus(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public record CogResult(
            double cogOffsetYMm,
            double cogOffsetZMm,
            double cameraPosYMm,
            double cameraPosZMm,
            double batteryPosYMm,
            double batteryPosZMm,
            double batteryWeightGrams,
            double cameraWeightGrams,
            double remainingMassGrams,
            double recommendedBatteryShiftMm,
            double idealBatteryOffsetYMm,
            BalanceStatus status,
            String offsetText,
            String recommendationText,
            String verticalNote
    ) {}

    private CogCalculator() {}

    public static double estimateBatteryWeightGrams(int cells, int mah) {
        int safeCells = Math.max(1, cells);
        int safeMah = Math.max(100, mah);
        double raw = safeCells * safeMah * 0.024 + 18.0;
        return Math.round(raw / 5.0) * 5.0;
    }

    public static CogResult calculate(DroneProfile profile) {
        double batWeight = profile.getBatteryWeightGrams() > 0
                ? profile.getBatteryWeightGrams()
                : estimateBatteryWeightGrams(profile.getBatteryCells(), profile.getBatteryMah());
        return calculate(
                profile.getFrameType(),
                profile.getArmDxMm(),
                profile.getArmDyMm(),
                profile.getAuwGrams(),
                profile.getMotorWeightGrams(),
                profile.isHasActionCam(),
                profile.getCamWeightGrams(),
                profile.getBatteryPosition(),
                profile.getBatteryOffsetYMm(),
                profile.getBatteryOffsetZMm(),
                profile.getCamOffsetZMm(),
                batWeight
        );
    }

    public static CogResult calculate(
            FrameType frameType,
            double armDxMm,
            double armDyMm,
            double auwGrams,
            double motorWeightGrams,
            boolean hasActionCam,
            double camWeightGrams,
            BatteryPosition batteryPosition,
            double batteryOffsetYMm,
            double batteryOffsetZMm,
            double camOffsetZMm,
            double batteryWeightGrams
    ) {
        double safeDy = Math.max(60.0, armDyMm);
        double safeBatWeight = Math.max(10.0, batteryWeightGrams);
        double effectiveCamWeight = hasActionCam ? Math.max(0.0, camWeightGrams) : 0.0;
        double safeAuw = Math.max(safeBatWeight + effectiveCamWeight + 20.0, auwGrams);

        double cameraPosYMm = safeDy * 0.45;
        double cameraPosZMm = hasActionCam ? camOffsetZMm : 0.0;
        double batteryPosYMm = batteryOffsetYMm;
        double batteryPosZMm = batteryOffsetZMm;
        double remainingMassGrams = Math.max(20.0, safeAuw - safeBatWeight - effectiveCamWeight);

        double totalMass = effectiveCamWeight + safeBatWeight + remainingMassGrams;

        // Weighted Y-axis CoG
        double cogOffsetYMm = (effectiveCamWeight * cameraPosYMm + safeBatWeight * batteryPosYMm) / totalMass;

        // Weighted Z-axis CoG (relative to thrust/prop plane Z = 0)
        double cogOffsetZMm = (effectiveCamWeight * cameraPosZMm + safeBatWeight * batteryPosZMm) / totalMass;

        // Ideal battery Y offset to center Y CoG
        double idealBatteryOffsetYMm = -(effectiveCamWeight * cameraPosYMm) / safeBatWeight;
        double recommendedShiftMm = idealBatteryOffsetYMm - batteryPosYMm;

        double absOffset = Math.abs(cogOffsetYMm);
        BalanceStatus status = absOffset <= 2.0
                ? BalanceStatus.IDEAL
                : (absOffset <= 6.0 ? BalanceStatus.SLIGHT_SHIFT : BalanceStatus.MAJOR_SHIFT);

        String offsetText;
        if (absOffset < 0.05) {
            offsetText = "0.0 mm Merkezde";
        } else if (cogOffsetYMm > 0) {
            offsetText = String.format("+%.1f mm Önde", cogOffsetYMm);
        } else {
            offsetText = String.format("%.1f mm Arkada", cogOffsetYMm);
        }

        String recommendationText;
        if (Math.abs(recommendedShiftMm) < 0.3) {
            recommendationText = "Denge optimum seviyede. Batarya konumu ideal.";
        } else if (recommendedShiftMm > 0) {
            recommendationText = String.format("Bataryayı ~%.1f mm öne kaydırın", recommendedShiftMm);
        } else {
            recommendationText = String.format("Bataryayı ~%.1f mm geriye kaydırın", Math.abs(recommendedShiftMm));
        }

        String verticalNote;
        if (cogOffsetZMm > 12.0) {
            verticalNote = "Yüksek CoG: Roll/Pitch atalet momenti arttı, daha dengeli dönüş için P/D kazancı buna göre ölçeklendi.";
        } else if (cogOffsetZMm < -10.0) {
            verticalNote = "Düşük CoG (sarkaç / pendulum etkisi): Roll/Pitch dönüşlerinde gövde doğal olarak toparlanır.";
        } else {
            verticalNote = "Dikey CoG itki düzlemine yakın (dengeli).";
        }

        return new CogResult(
                cogOffsetYMm, cogOffsetZMm,
                cameraPosYMm, cameraPosZMm,
                batteryPosYMm, batteryPosZMm,
                safeBatWeight, effectiveCamWeight, remainingMassGrams,
                recommendedShiftMm, idealBatteryOffsetYMm,
                status, offsetText, recommendationText, verticalNote
        );
    }
}
