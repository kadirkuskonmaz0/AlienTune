package com.alientune.ui;

import com.alientune.engine.StepResponseSimulator.SimulationPoint;
import com.alientune.engine.StepResponseSimulator.SimulationResult;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

import java.util.List;

/**
 * Minimalist dark blueprint Canvas displaying the live 2 kHz Step Response simulation:
 * Setpoint (dashed gray), Simulated Gyro (crisp white), and optional muted P / I / D traces.
 */
public class StepSimCanvas extends Canvas {

    private SimulationResult result;
    private boolean showP = false;
    private boolean showI = false;
    private boolean showD = false;

    public StepSimCanvas(double width, double height) {
        super(width, height);
        redraw();
    }

    public void setResult(SimulationResult result) {
        this.result = result;
        redraw();
    }

    public void setComponentVisibility(boolean showP, boolean showI, boolean showD) {
        this.showP = showP;
        this.showI = showI;
        this.showD = showD;
        redraw();
    }

    public void redraw() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) return;

        GraphicsContext gc = getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        // Background #0A0A0A
        gc.setFill(Theme.BG);
        gc.fillRect(0, 0, w, h);

        double padL = 42, padR = 16, padT = 22, padB = 26;
        double pw = w - padL - padR;
        double ph = h - padT - padB;
        double maxMs = 500.0;
        double minY = -0.35;
        double maxY = 1.45;

        // Grid
        gc.setStroke(Color.web("#191919"));
        gc.setLineWidth(0.75);
        gc.setFont(Font.font("Consolas", 8.5));
        for (int ms = 0; ms <= 500; ms += 100) {
            double x = padL + (ms / maxMs) * pw;
            gc.strokeLine(x, padT, x, padT + ph);
            gc.setFill(Theme.SECONDARY);
            gc.setTextAlign(TextAlignment.CENTER);
            gc.fillText(ms + " ms", x, h - 9);
        }
        for (double yVal : new double[]{0.0, 0.5, 1.0, 1.25}) {
            double y = padT + ph - ((yVal - minY) / (maxY - minY)) * ph;
            gc.strokeLine(padL, y, padL + pw, y);
            gc.setFill(Theme.SECONDARY);
            gc.setTextAlign(TextAlignment.RIGHT);
            gc.fillText(String.format("%.2f", yVal), padL - 6, y + 3);
        }

        // ±2% settling band around 1.0
        double yBandTop = padT + ph - ((1.02 - minY) / (maxY - minY)) * ph;
        double yBandBot = padT + ph - ((0.98 - minY) / (maxY - minY)) * ph;
        gc.setFill(Color.web("#F0F0F0", 0.04));
        gc.fillRect(padL, yBandTop, pw, yBandBot - yBandTop);

        // Plot frame border
        gc.setStroke(Theme.BORDER);
        gc.setLineWidth(1.0);
        gc.strokeRect(padL, padT, pw, ph);

        // Legend
        gc.setFont(Font.font("Consolas", 8.5));
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setFill(Theme.SECONDARY);
        gc.fillText("┄ SETPOINT", padL, 14);
        gc.setFill(Theme.PRIMARY);
        gc.fillText("── GYRO (SIM)", padL + 74, 14);
        if (showP) {
            gc.setFill(Color.web("#6B8EAD"));
            gc.fillText("── P", padL + 168, 14);
        }
        if (showI) {
            gc.setFill(Color.web("#7F9E84"));
            gc.fillText("── I", padL + 206, 14);
        }
        if (showD) {
            gc.setFill(Color.web("#AD7A7A"));
            gc.fillText("── D", padL + 244, 14);
        }

        if (result == null || result.points().isEmpty()) {
            gc.setFill(Theme.SECONDARY);
            gc.setTextAlign(TextAlignment.CENTER);
            gc.fillText("Simülasyon verisi yok", padL + pw / 2.0, padT + ph / 2.0);
            return;
        }

        List<SimulationPoint> pts = result.points();

        // Optional muted P / I / D component curves
        if (showP) {
            plotLine(gc, pts, padL, padT, pw, ph, maxMs, minY, maxY, Color.web("#6B8EAD", 0.65), 1.0, p -> p.pOut());
        }
        if (showI) {
            plotLine(gc, pts, padL, padT, pw, ph, maxMs, minY, maxY, Color.web("#7F9E84", 0.65), 1.0, p -> p.iOut());
        }
        if (showD) {
            plotLine(gc, pts, padL, padT, pw, ph, maxMs, minY, maxY, Color.web("#AD7A7A", 0.65), 1.0, p -> p.dOut());
        }

        // Setpoint (dashed gray)
        gc.setStroke(Color.web("#7A7A7A"));
        gc.setLineWidth(1.1);
        gc.setLineDashes(4, 3);
        plotLine(gc, pts, padL, padT, pw, ph, maxMs, minY, maxY, Color.web("#7A7A7A"), 1.1, SimulationPoint::setpoint);
        gc.setLineDashes((double[]) null);

        // Simulated Gyro response (crisp white)
        plotLine(gc, pts, padL, padT, pw, ph, maxMs, minY, maxY, Theme.PRIMARY, 1.75, SimulationPoint::gyroRate);
    }

    @FunctionalInterface
    private interface PointExtractor {
        double get(SimulationPoint p);
    }

    private void plotLine(GraphicsContext gc, List<SimulationPoint> pts,
                          double padL, double padT, double pw, double ph,
                          double maxMs, double minY, double maxY,
                          Color color, double width, PointExtractor extractor) {
        gc.setStroke(color);
        gc.setLineWidth(width);
        gc.beginPath();
        // Draw every 2nd point (500 vertices across ~800px = razor sharp & fast)
        for (int i = 0; i < pts.size(); i += 2) {
            SimulationPoint pt = pts.get(i);
            double x = padL + (pt.timeMs() / maxMs) * pw;
            double v = Math.max(minY, Math.min(maxY, extractor.get(pt)));
            double y = padT + ph - ((v - minY) / (maxY - minY)) * ph;
            if (i == 0) gc.moveTo(x, y);
            else gc.lineTo(x, y);
        }
        gc.stroke();
    }
}
