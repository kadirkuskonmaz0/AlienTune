package com.alientune.engine;

import com.alientune.model.DroneProfile;
import com.alientune.model.PidResult;

/**
 * Exports a calculated PidResult into copy-paste-ready Betaflight CLI commands.
 */
public final class BetaflightCliExporter {

    private BetaflightCliExporter() {}

    public static String export(DroneProfile profile, PidResult pid) {
        if (profile == null || pid == null) {
            return "# Önce 'PID HESAPLA' butonuna basarak değerleri oluşturun.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("# ==========================================\n");
        sb.append("# AlienTune // Betaflight CLI Export\n");
        sb.append("# Profil : ").append(profile.getName()).append("\n");
        sb.append("# Gövde  : ").append(profile.getFrameType().getDisplayName())
          .append(" | Stil: ").append(profile.getFlightStyle().getDisplayName())
          .append(" (ζ=").append(String.format("%.2f", pid.getDampingRatioZeta())).append(")\n");
        sb.append("# Fizik  : Ixx=").append(String.format("%.5f", pid.getIxxKgM2()))
          .append(" | Iyy=").append(String.format("%.5f", pid.getIyyKgM2()))
          .append(" kg·m² | TWR=").append(String.format("%.2f", pid.getTwr()))
          .append(":1 | Hover=").append(String.format("%.0f%%", pid.getEstimatedHoverThrottlePercent())).append("\n");
        sb.append("# ==========================================\n\n");

        sb.append("# --- PID (Roll / Pitch / Yaw) ---\n");
        sb.append("set p_roll = ").append(pid.getpRoll()).append("\n");
        sb.append("set i_roll = ").append(pid.getiRoll()).append("\n");
        sb.append("set d_roll = ").append(pid.getdRoll()).append("\n");
        sb.append("set d_min_roll = ").append(pid.getdMinRoll()).append("\n");
        sb.append("set f_roll = ").append(pid.getFfRoll()).append("\n\n");

        sb.append("set p_pitch = ").append(pid.getpPitch()).append("\n");
        sb.append("set i_pitch = ").append(pid.getiPitch()).append("\n");
        sb.append("set d_pitch = ").append(pid.getdPitch()).append("\n");
        sb.append("set d_min_pitch = ").append(pid.getdMinPitch()).append("\n");
        sb.append("set f_pitch = ").append(pid.getFfPitch()).append("\n\n");

        sb.append("set p_yaw = ").append(pid.getpYaw()).append("\n");
        sb.append("set i_yaw = ").append(pid.getiYaw()).append("\n");
        sb.append("set d_yaw = ").append(pid.getdYaw()).append("\n");
        sb.append("set d_min_yaw = ").append(pid.getdMinYaw()).append("\n");
        sb.append("set f_yaw = ").append(pid.getFfYaw()).append("\n\n");

        sb.append("# --- Low-Pass Filter (Hz) ---\n");
        sb.append("set gyro_lpf1_static_hz = ").append(pid.getGyroLpf1Hz()).append("\n");
        sb.append("set gyro_lpf2_static_hz = ").append(pid.getGyroLpf2Hz()).append("\n");
        sb.append("set dterm_lpf1_static_hz = ").append(pid.getDtermLpf1Hz()).append("\n");
        sb.append("set dterm_lpf2_static_hz = ").append(pid.getDtermLpf2Hz()).append("\n\n");

        sb.append("# Kontrolcüde uygulamak için alttaki satırın başındaki # işaretini kaldırın:\n");
        sb.append("# save\n");

        return sb.toString();
    }
}
