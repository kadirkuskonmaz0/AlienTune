package com.alientune.ui;

import com.alientune.engine.CogCalculator.CogResult;
import com.alientune.model.DroneProfile;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

/**
 * Minimalist black-and-white Side Profile (Y-Z plane) blueprint Canvas.
 * Displays the carbon frame line, dashed prop/thrust plane (Z = 0),
 * battery box, front action camera box, and live CoG (Y, Z) marker.
 */
public class SideProfileCogCanvas extends Canvas {

    private boolean hasActionCam = false;
    private double armDyMm = 159.0;
    private CogResult cogResult;

    public SideProfileCogCanvas(double width, double height) {
        super(width, height);
    }

    public void updateState(DroneProfile profile, CogResult result) {
        this.hasActionCam = profile.isHasActionCam();
        this.armDyMm = Math.max(60.0, profile.getArmDyMm());
        this.cogResult = result;
        redraw();
    }

    public void redraw() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) return;

        GraphicsContext gc = getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        gc.setFill(Theme.BG);
        gc.fillRect(0, 0, w, h);

        double cx = w / 2.0;
        double cy = h / 2.0 + 4.0;
        double ppm = Math.min((w - 110.0) / Math.max(160.0, armDyMm * 1.45), (h - 46.0) / 110.0);
        ppm = Math.max(0.85, Math.min(2.2, ppm));

        // Subtle grid
        gc.setStroke(Color.web("#141414"));
        gc.setLineWidth(0.7);
        double stepPx = 15.0 * ppm;
        for (double x = cx % stepPx; x < w; x += stepPx) {
            gc.strokeLine(x, 0, x, h);
        }
        for (double y = cy % stepPx; y < h; y += stepPx) {
            gc.strokeLine(0, y, w, y);
        }

        // Prop / thrust plane (Z = 0)
        gc.setStroke(Color.web("#484848"));
        gc.setLineWidth(1.0);
        gc.setLineDashes(5, 4);
        gc.strokeLine(22, cy, w - 22, cy);
        gc.setLineDashes((double[]) null);

        // Carbon main frame plate silhouette
        double halfLen = (armDyMm / 2.0) * ppm;
        double frameHalfY = Math.max(42, halfLen * 0.72);
        gc.setStroke(Theme.PRIMARY);
        gc.setLineWidth(2.2);
        gc.strokeLine(cx - frameHalfY, cy + 2, cx + frameHalfY, cy + 2);

        // Rear & Front motor + prop side profiles (right = +Y front/nose)
        double rearX = cx - halfLen;
        double frontX = cx + halfLen;
        for (double mx : new double[]{rearX, frontX}) {
            gc.setStroke(Color.web("#7A7A7A"));
            gc.setLineWidth(1.4);
            gc.strokeLine(mx, cy + 2, mx, cy - 8);
            gc.setStroke(Theme.PRIMARY);
            gc.setLineWidth(1.2);
            gc.strokeLine(mx - 20, cy - 10, mx + 20, cy - 10);
            gc.setFill(Color.web("#121212"));
            gc.fillRect(mx - 5, cy - 7, 10, 7);
            gc.strokeRect(mx - 5, cy - 7, 10, 7);
        }

        if (cogResult != null) {
            // Battery box at (Y, Z)
            double bx = cx + cogResult.batteryPosYMm() * ppm;
            double by = cy - cogResult.batteryPosZMm() * ppm;
            double bw = Math.max(44, 58 * ppm);
            double bh = Math.max(14, 18 * ppm);
            gc.setFill(Color.web("#F0F0F0", 0.12));
            gc.fillRect(bx - bw / 2.0, by - bh / 2.0, bw, bh);
            gc.setStroke(Color.web("#B0B0B0"));
            gc.setLineWidth(1.1);
            gc.setLineDashes(3, 2);
            gc.strokeRect(bx - bw / 2.0, by - bh / 2.0, bw, bh);
            gc.setLineDashes((double[]) null);
            gc.setFill(Color.web("#B0B0B0"));
            gc.setFont(Font.font("Consolas", 8.5));
            gc.setTextAlign(TextAlignment.CENTER);
            gc.fillText(String.format("BAT Z%+.0f", cogResult.batteryPosZMm()), bx, by + 3);

            // Front action camera box if enabled
            if (hasActionCam) {
                double camX = cx + cogResult.cameraPosYMm() * ppm;
                double camY = cy - cogResult.cameraPosZMm() * ppm;
                double cw = Math.max(18, 22 * ppm);
                double ch = Math.max(16, 20 * ppm);
                gc.setFill(Color.web("#1D1D1D"));
                gc.fillRect(camX - cw / 2.0, camY - ch / 2.0, cw, ch);
                gc.setStroke(Theme.PRIMARY);
                gc.setLineWidth(1.1);
                gc.strokeRect(camX - cw / 2.0, camY - ch / 2.0, cw, ch);
                gc.setFill(Theme.PRIMARY);
                gc.setFont(Font.font("Consolas", 8));
                gc.fillText("CAM", camX, camY + 3);
            }

            // Live CoG (Y, Z) marker
            double gx = cx + cogResult.cogOffsetYMm() * ppm;
            double gy = cy - cogResult.cogOffsetZMm() * ppm;
            gy = Math.max(18, Math.min(h - 18, gy));

            Color markerColor = Math.abs(cogResult.cogOffsetZMm()) > 12.0
                    ? Color.web("#E09090") : Theme.PRIMARY;
            gc.setStroke(markerColor);
            gc.setLineWidth(1.3);
            gc.strokeOval(gx - 8, gy - 8, 16, 16);
            gc.strokeLine(gx - 14, gy, gx + 14, gy);
            gc.strokeLine(gx, gy - 14, gx, gy + 14);
            gc.setFill(markerColor);
            gc.fillOval(gx - 3, gy - 3, 6, 6);

            gc.setFont(Font.font("Consolas", 8.5));
            gc.setTextAlign(TextAlignment.LEFT);
            gc.fillText(String.format("CoG Z: %+.1f mm", cogResult.cogOffsetZMm()), 14, h - 10);
        }

        // Labels
        gc.setFill(Theme.SECONDARY);
        gc.setFont(Font.font("Consolas", 8.5));
        gc.setTextAlign(TextAlignment.LEFT);
        gc.fillText("YANDAN GÖRÜNÜM (Y–Z) // İTKİ DÜZLEMİ Z=0", 14, 15);
        gc.setTextAlign(TextAlignment.RIGHT);
        gc.fillText("ARKA ◄  ► ÖN (+Y)", w - 14, 15);
    }
}
