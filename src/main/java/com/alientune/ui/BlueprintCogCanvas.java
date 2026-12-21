package com.alientune.ui;

import com.alientune.engine.CogCalculator.BalanceStatus;
import com.alientune.engine.CogCalculator.CogResult;
import com.alientune.model.BatteryPosition;
import com.alientune.model.DroneProfile;
import com.alientune.model.FrameType;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

/**
 * Interactive engineering blueprint Canvas for the CoG Assistant (Step 3).
 * Renders the top-down frame scaled by real armDxMm/armDyMm ratios,
 * geometric thrust center (0,0), action camera box, battery footprint,
 * and live calculated CoG crosshair.
 *
 * Screen coordinate mapping:
 *   +Y (forward / nose) maps UP (smaller screen Y).
 *   -Y (rear) maps DOWN (larger screen Y).
 */
public class BlueprintCogCanvas extends Canvas {

    private FrameType frameType = FrameType.TRUE_X;
    private double armDxMm = 159.0;
    private double armDyMm = 159.0;
    private boolean hasActionCam = false;
    private BatteryPosition batteryPosition = BatteryPosition.TOP;
    private CogResult cogResult;

    public BlueprintCogCanvas(double width, double height) {
        super(width, height);
    }

    public void updateState(DroneProfile profile, CogResult result) {
        this.frameType = profile.getFrameType() != null ? profile.getFrameType() : FrameType.TRUE_X;
        this.armDxMm = Math.max(60.0, profile.getArmDxMm());
        this.armDyMm = Math.max(60.0, profile.getArmDyMm());
        this.hasActionCam = profile.isHasActionCam();
        this.batteryPosition = profile.getBatteryPosition() != null ? profile.getBatteryPosition() : BatteryPosition.TOP;
        this.cogResult = result;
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

        double cx = w / 2.0;
        double cy = h / 2.0;

        // Compute pixels-per-mm so frame fits cleanly with comfortable margins
        double maxSpanX = Math.max(armDxMm, 120.0) * 1.65;
        double maxSpanY = Math.max(armDyMm, 120.0) * 1.75;
        double ppm = Math.min((w - 110.0) / maxSpanX, (h - 96.0) / maxSpanY);
        ppm = Math.max(0.55, Math.min(2.6, ppm));

        // 1. Engineering grid & X/Y axes
        drawGrid(gc, w, h, cx, cy, ppm);
        drawAxes(gc, w, h, cx, cy);

        // 2. Motor coordinates derived from real armDxMm & armDyMm ratios
        double halfDx = (armDxMm / 2.0) * ppm;
        double halfDy = (armDyMm / 2.0) * ppm;
        double[][] motors = computeMotorPoints(cx, cy, halfDx, halfDy);

        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineJoin(StrokeLineJoin.ROUND);

        // 3. Structural frame (ducts, arms, center plate, motors/props)
        if (frameType == FrameType.CINEWHOOP) {
            drawCinewhoopDucts(gc, motors, ppm);
        }
        drawArms(gc, cx, cy, motors, ppm);
        drawCenterPlate(gc, cx, cy, halfDx, halfDy);
        drawMotorsAndProps(gc, motors, ppm);

        // 4. Battery footprint (shifts live with slider)
        if (cogResult != null) {
            drawBatteryFootprint(gc, cx, cy, halfDx, halfDy, cogResult.batteryPosYMm(), ppm);
        }

        // 5. Action camera box at nose (+armDyMm * 0.45)
        if (hasActionCam && cogResult != null) {
            drawActionCamera(gc, cx, cy, cogResult.cameraPosYMm(), ppm);
        }

        // 6. Dimension indicators for armDxMm / armDyMm
        drawDimensions(gc, cx, cy, motors);

        // 7. Nose direction indicator
        drawNoseIndicator(gc, cx, cy - halfDy - 24);

        // 8. Geometric thrust center (0,0)
        drawGeometricCenter(gc, cx, cy);

        // 9. Calculated live CoG marker
        if (cogResult != null) {
            drawCogMarker(gc, cx, cy, cogResult, ppm);
        }

        // 10. Blueprint corner ticks & scale legend
        drawCornerTicks(gc, w, h);
        drawLegend(gc, w, h, ppm);
    }

    private double[][] computeMotorPoints(double cx, double cy, double halfDx, double halfDy) {
        // Order: FL, FR, RL, RR (negative screen Y = front/nose)
        return switch (frameType) {
            case WIDE_X -> new double[][]{
                    {cx - halfDx * 1.12, cy - halfDy * 0.94},
                    {cx + halfDx * 1.12, cy - halfDy * 0.94},
                    {cx - halfDx * 0.88, cy + halfDy * 1.04},
                    {cx + halfDx * 0.88, cy + halfDy * 1.04}
            };
            case LONG_RANGE -> new double[][]{
                    {cx - halfDx * 1.06, cy - halfDy * 0.96},
                    {cx + halfDx * 1.06, cy - halfDy * 0.96},
                    {cx - halfDx * 0.98, cy + halfDy * 1.02},
                    {cx + halfDx * 0.98, cy + halfDy * 1.02}
            };
            default -> new double[][]{
                    {cx - halfDx, cy - halfDy},
                    {cx + halfDx, cy - halfDy},
                    {cx - halfDx, cy + halfDy},
                    {cx + halfDx, cy + halfDy}
            };
        };
    }

    private void drawGrid(GraphicsContext gc, double w, double h, double cx, double cy, double ppm) {
        double minorMm = 10.0;
        double majorMm = 50.0;
        double minorPx = minorMm * ppm;
        double majorPx = majorMm * ppm;

        if (minorPx >= 8.0) {
            gc.setStroke(Color.web("#141414"));
            gc.setLineWidth(0.7);
            for (double x = cx % minorPx; x < w; x += minorPx) {
                gc.strokeLine(x, 0, x, h);
            }
            for (double y = cy % minorPx; y < h; y += minorPx) {
                gc.strokeLine(0, y, w, y);
            }
        }

        gc.setStroke(Color.web("#202020"));
        gc.setLineWidth(0.95);
        for (double x = cx % majorPx; x < w; x += majorPx) {
            gc.strokeLine(x, 0, x, h);
        }
        for (double y = cy % majorPx; y < h; y += majorPx) {
            gc.strokeLine(0, y, w, y);
        }
    }

    private void drawAxes(GraphicsContext gc, double w, double h, double cx, double cy) {
        gc.setStroke(Color.web("#2C2C2C"));
        gc.setLineWidth(1.0);
        gc.setLineDashes(5, 5);
        gc.strokeLine(16, cy, w - 16, cy);
        gc.strokeLine(cx, 16, cx, h - 16);
        gc.setLineDashes((double[]) null);

        gc.setFill(Color.web("#555555"));
        gc.setFont(Font.font("Consolas", 9.5));
        gc.setTextAlign(TextAlignment.LEFT);
        gc.fillText("+X", w - 34, cy - 6);
        gc.fillText("-X", 18, cy - 6);
        gc.fillText("+Y (ÖN)", cx + 6, 26);
        gc.fillText("-Y (ARKA)", cx + 6, h - 22);
    }

    private void drawCinewhoopDucts(GraphicsContext gc, double[][] motors, double ppm) {
        double outerR = Math.max(26, 38 * ppm);
        double innerR = outerR * 0.84;
        for (double[] m : motors) {
            gc.setStroke(Color.web("#3D3D3D"));
            gc.setLineWidth(1.2);
            gc.strokeOval(m[0] - outerR, m[1] - outerR, outerR * 2, outerR * 2);
            gc.setStroke(Theme.PRIMARY);
            gc.setLineWidth(0.95);
            gc.strokeOval(m[0] - innerR, m[1] - innerR, innerR * 2, innerR * 2);
        }
    }

    private void drawArms(GraphicsContext gc, double cx, double cy, double[][] motors, double ppm) {
        double armW = Math.max(7.0, 10.5 * ppm);

        if (frameType == FrameType.H_QUAD) {
            gc.setStroke(Theme.PRIMARY);
            gc.setLineWidth(1.3);
            gc.strokeLine(motors[0][0], motors[0][1], motors[1][0], motors[1][1]);
            gc.strokeLine(motors[2][0], motors[2][1], motors[3][0], motors[3][1]);
            gc.setStroke(Color.web("#3A3A3A"));
            gc.setLineWidth(0.85);
            double hw = armW * 0.45;
            gc.strokeLine(motors[0][0], motors[0][1] - hw, motors[1][0], motors[1][1] - hw);
            gc.strokeLine(motors[0][0], motors[0][1] + hw, motors[1][0], motors[1][1] + hw);
            gc.strokeLine(motors[2][0], motors[2][1] - hw, motors[3][0], motors[3][1] - hw);
            gc.strokeLine(motors[2][0], motors[2][1] + hw, motors[3][0], motors[3][1] + hw);
            return;
        }

        for (double[] m : motors) {
            double dx = m[0] - cx;
            double dy = m[1] - cy;
            double len = Math.hypot(dx, dy);
            if (len < 1) continue;
            double nx = -dy / len;
            double ny = dx / len;
            double hw = armW * 0.5;

            gc.setFill(Color.web("#111111"));
            double[] xs = {cx + nx * hw, m[0] + nx * hw * 0.72, m[0] - nx * hw * 0.72, cx - nx * hw};
            double[] ys = {cy + ny * hw, m[1] + ny * hw * 0.72, m[1] - ny * hw * 0.72, cy - ny * hw};
            gc.fillPolygon(xs, ys, 4);

            gc.setStroke(Theme.PRIMARY);
            gc.setLineWidth(1.2);
            gc.strokeLine(cx + nx * hw, cy + ny * hw, m[0] + nx * hw * 0.72, m[1] + ny * hw * 0.72);
            gc.strokeLine(cx - nx * hw, cy - ny * hw, m[0] - nx * hw * 0.72, m[1] - ny * hw * 0.72);

            gc.setStroke(Color.web("#404040"));
            gc.setLineWidth(0.75);
            gc.setLineDashes(3, 3);
            gc.strokeLine(cx, cy, m[0], m[1]);
            gc.setLineDashes((double[]) null);
        }
    }

    private void drawCenterPlate(GraphicsContext gc, double cx, double cy, double halfDx, double halfDy) {
        double pw = frameType == FrameType.H_QUAD ? halfDx * 0.62 : Math.max(30, halfDx * 0.46);
        double ph = frameType == FrameType.H_QUAD ? halfDy * 2.02 : Math.max(54, halfDy * 1.05);

        gc.setFill(Color.web("#0E0E0E"));
        gc.fillRect(cx - pw / 2.0, cy - ph / 2.0, pw, ph);
        gc.setStroke(Theme.PRIMARY);
        gc.setLineWidth(1.25);
        gc.strokeRect(cx - pw / 2.0, cy - ph / 2.0, pw, ph);

        // FC 30.5x30.5 inner stack outline
        double stack = Math.min(pw, ph) * 0.62;
        gc.setStroke(Color.web("#3E3E3E"));
        gc.setLineWidth(0.85);
        gc.strokeRect(cx - stack / 2.0, cy - stack / 2.0, stack, stack);
    }

    private void drawMotorsAndProps(GraphicsContext gc, double[][] motors, double ppm) {
        double motorR = Math.max(8.5, 13.0 * ppm);
        double propR = Math.max(24.0, Math.min(armDxMm, armDyMm) * 0.27 * ppm);
        String[] labels = {"M4 FL", "M2 FR", "M3 RL", "M1 RR"};

        for (int i = 0; i < 4; i++) {
            double x = motors[i][0];
            double y = motors[i][1];

            gc.setStroke(Color.web("#333333"));
            gc.setLineWidth(0.9);
            gc.setLineDashes(4, 4);
            gc.strokeOval(x - propR, y - propR, propR * 2, propR * 2);
            gc.setLineDashes((double[]) null);

            gc.setFill(Theme.BG);
            gc.fillOval(x - motorR, y - motorR, motorR * 2, motorR * 2);
            gc.setStroke(Theme.PRIMARY);
            gc.setLineWidth(1.25);
            gc.strokeOval(x - motorR, y - motorR, motorR * 2, motorR * 2);

            double shaft = Math.max(1.8, motorR * 0.25);
            gc.setFill(Theme.PRIMARY);
            gc.fillOval(x - shaft, y - shaft, shaft * 2, shaft * 2);

            gc.setFill(Theme.SECONDARY);
            gc.setFont(Font.font("Consolas", 9.0));
            gc.setTextAlign(i % 2 == 0 ? TextAlignment.RIGHT : TextAlignment.LEFT);
            double lx = i % 2 == 0 ? x - motorR - 7 : x + motorR + 7;
            double ly = i < 2 ? y - motorR - 2 : y + motorR + 10;
            gc.fillText(labels[i], lx, ly);
        }
    }

    private void drawBatteryFootprint(GraphicsContext gc, double cx, double cy,
                                      double halfDx, double halfDy, double batYMm, double ppm) {
        double bw = Math.max(24, halfDx * 0.36);
        double bh = Math.max(46, Math.min(halfDy * 0.86, 76 * ppm));
        double by = cy - batYMm * ppm;

        gc.setFill(batteryPosition == BatteryPosition.TOP
                ? Color.web("#F0F0F0", 0.08)
                : Color.web("#7A7A7A", 0.06));
        gc.fillRect(cx - bw / 2.0, by - bh / 2.0, bw, bh);

        gc.setStroke(Color.web("#8A8A8A"));
        gc.setLineWidth(1.0);
        gc.setLineDashes(3, 2);
        gc.strokeRect(cx - bw / 2.0, by - bh / 2.0, bw, bh);
        gc.setLineDashes((double[]) null);

        gc.setFill(Color.web("#8A8A8A"));
        gc.setFont(Font.font("Consolas", 8.5));
        gc.setTextAlign(TextAlignment.LEFT);
        String tag = (batteryPosition == BatteryPosition.TOP ? "BAT [TOP] " : "BAT [BTM] ")
                + String.format("%+.0fmm", batYMm);
        gc.fillText(tag, cx + bw / 2.0 + 6, by + 3);
    }

    private void drawActionCamera(GraphicsContext gc, double cx, double cy, double camYMm, double ppm) {
        double camW = Math.max(24, 34 * ppm);
        double camH = Math.max(14, 18 * ppm);
        double camScreenY = cy - camYMm * ppm;

        gc.setFill(Color.web("#1A1A1A"));
        gc.fillRect(cx - camW / 2.0, camScreenY - camH / 2.0, camW, camH);
        gc.setStroke(Theme.PRIMARY);
        gc.setLineWidth(1.1);
        gc.strokeRect(cx - camW / 2.0, camScreenY - camH / 2.0, camW, camH);

        // Lens circle facing forward
        double lensR = Math.max(2.5, 4.0 * ppm);
        gc.strokeOval(cx - lensR, camScreenY - camH / 2.0 - lensR * 0.55, lensR * 2, lensR * 1.1);

        gc.setFill(Theme.PRIMARY);
        gc.setFont(Font.font("Consolas", 8.5));
        gc.setTextAlign(TextAlignment.LEFT);
        gc.fillText("CAM", cx + camW / 2.0 + 6, camScreenY + 3);
    }

    private void drawDimensions(GraphicsContext gc, double cx, double cy, double[][] motors) {
        gc.setFont(Font.font("Consolas", 9.0));
        gc.setTextAlign(TextAlignment.CENTER);

        double topY = Math.min(motors[0][1], motors[1][1]) - 18;
        if (topY > 30) {
            gc.setStroke(Color.web("#3D3D3D"));
            gc.setLineWidth(0.8);
            gc.strokeLine(motors[0][0], topY, motors[1][0], topY);
            gc.fillText(String.format("dx %.0f mm", armDxMm), cx, topY - 4);
        }

        double leftX = Math.min(motors[0][0], motors[2][0]) - 28;
        if (leftX > 26) {
            gc.setStroke(Color.web("#3D3D3D"));
            gc.setLineWidth(0.8);
            gc.strokeLine(leftX, motors[0][1], leftX, motors[2][1]);
            gc.save();
            gc.translate(leftX - 8, cy);
            gc.rotate(-90);
            gc.setFill(Theme.SECONDARY);
            gc.fillText(String.format("dy %.0f mm", armDyMm), 0, 3);
            gc.restore();
        }
    }

    private void drawNoseIndicator(GraphicsContext gc, double cx, double y) {
        if (y < 24) return;
        gc.setStroke(Theme.PRIMARY);
        gc.setLineWidth(1.2);
        gc.strokeLine(cx, y - 5, cx - 5, y + 3);
        gc.strokeLine(cx, y - 5, cx + 5, y + 3);
    }

    private void drawGeometricCenter(GraphicsContext gc, double cx, double cy) {
        gc.setStroke(Color.web("#7A7A7A"));
        gc.setLineWidth(1.0);
        gc.strokeLine(cx - 10, cy, cx + 10, cy);
        gc.strokeLine(cx, cy - 10, cx, cy + 10);
        gc.strokeOval(cx - 5, cy - 5, 10, 10);

        gc.setFill(Color.web("#7A7A7A"));
        gc.setFont(Font.font("Consolas", 8.5));
        gc.setTextAlign(TextAlignment.RIGHT);
        gc.fillText("GEOMETRİK MERKEZ", cx - 14, cy + 14);
    }

    private void drawCogMarker(GraphicsContext gc, double cx, double cy, CogResult res, double ppm) {
        double gy = cy - res.cogOffsetYMm() * ppm;
        gy = Math.max(26, Math.min(getHeight() - 26, gy));

        Color statusColor = switch (res.status()) {
            case IDEAL -> Color.web("#F0F0F0");
            case SLIGHT_SHIFT -> Color.web("#CFCFCF");
            case MAJOR_SHIFT -> Color.web("#E08080");
        };

        // Offset line from geometric center to CoG
        if (Math.abs(cy - gy) > 2.0) {
            gc.setStroke(statusColor);
            gc.setLineWidth(1.1);
            gc.strokeLine(cx, cy, cx, gy);
        }

        // Outer crosshair ring
        gc.setStroke(statusColor);
        gc.setLineWidth(1.4);
        gc.strokeOval(cx - 12, gy - 12, 24, 24);

        // Reticle arms
        gc.strokeLine(cx - 22, gy, cx - 6, gy);
        gc.strokeLine(cx + 6, gy, cx + 22, gy);
        gc.strokeLine(cx, gy - 22, cx, gy - 6);
        gc.strokeLine(cx, gy + 6, cx, gy + 22);

        // Solid filled center dot
        gc.setFill(statusColor);
        gc.fillOval(cx - 4.0, gy - 4.0, 8.0, 8.0);

        // Label badge
        String text = String.format("CoG  %+.1f mm", res.cogOffsetYMm());
        double badgeW = 92;
        double bx = cx - badgeW - 22;
        double by = gy - 8;
        if (Math.abs(by - (cy + 4)) < 16) {
            by = gy - 26;
        }
        gc.setFill(Theme.BG);
        gc.fillRect(bx, by, badgeW, 16);
        gc.setStroke(statusColor);
        gc.setLineWidth(0.9);
        gc.strokeRect(bx, by, badgeW, 16);

        gc.setFill(statusColor);
        gc.setFont(Font.font("Consolas", 9.0));
        gc.setTextAlign(TextAlignment.CENTER);
        gc.fillText(text, bx + badgeW / 2.0, by + 11.5);
    }

    private void drawCornerTicks(GraphicsContext gc, double w, double h) {
        double m = 10, len = 10;
        gc.setStroke(Color.web("#3A3A3A"));
        gc.setLineWidth(1.0);
        gc.strokeLine(m, m, m + len, m);
        gc.strokeLine(m, m, m, m + len);
        gc.strokeLine(w - m, m, w - m - len, m);
        gc.strokeLine(w - m, m, w - m, m + len);
        gc.strokeLine(m, h - m, m + len, h - m);
        gc.strokeLine(m, h - m, m, h - m - len);
        gc.strokeLine(w - m, h - m, w - m - len, h - m);
        gc.strokeLine(w - m, h - m, w - m, h - m - len);
    }

    private void drawLegend(GraphicsContext gc, double w, double h, double ppm) {
        gc.setFill(Theme.SECONDARY);
        gc.setFont(Font.font("Consolas", 9.0));
        gc.setTextAlign(TextAlignment.LEFT);
        gc.fillText("CoG BLUEPRINT // " + frameType.getDisplayName().toUpperCase(), 20, h - 14);
        gc.setTextAlign(TextAlignment.RIGHT);
        gc.fillText(String.format("ÖLÇEK: %.2f px/mm", ppm), w - 20, h - 14);
    }
}
