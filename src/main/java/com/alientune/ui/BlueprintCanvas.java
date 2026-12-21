package com.alientune.ui;

import com.alientune.model.FrameType;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

/**
 * Technical blueprint Canvas renderer for FPV frame top-down schematics.
 * Supports:
 *  - Mini schematic mode (used in Step 1 frame selection cards & Hangar preview)
 *  - Detailed grid mode (used in Step 2 geometry preview, Step 3 CoG Canvas, Dashboard)
 */
public class BlueprintCanvas extends Canvas {

    private FrameType frameType = FrameType.TRUE_X;
    private boolean showGrid = false;
    private boolean showDimensions = false;
    private boolean showCogMarker = false;
    private boolean selected = false;
    private double cogOffsetX = 0.0; // normalized mm-like offset (-60..60)
    private double cogOffsetY = 0.0;
    private String dimDiagonal = "";
    private String dimDx = "";
    private String dimDy = "";

    public BlueprintCanvas(double width, double height) {
        super(width, height);
    }

    public void setFrameType(FrameType frameType) {
        this.frameType = frameType == null ? FrameType.TRUE_X : frameType;
        redraw();
    }

    public void setShowGrid(boolean showGrid) {
        this.showGrid = showGrid;
        redraw();
    }

    public void setShowDimensions(boolean showDimensions) {
        this.showDimensions = showDimensions;
        redraw();
    }

    public void setDimensions(String diagonal, String dx, String dy) {
        this.dimDiagonal = diagonal == null ? "" : diagonal;
        this.dimDx = dx == null ? "" : dx;
        this.dimDy = dy == null ? "" : dy;
        redraw();
    }

    public void setShowCogMarker(boolean showCogMarker) {
        this.showCogMarker = showCogMarker;
        redraw();
    }

    public void setCogOffset(double xMm, double yMm) {
        this.cogOffsetX = xMm;
        this.cogOffsetY = yMm;
        redraw();
    }

    public double getCogOffsetX() { return cogOffsetX; }
    public double getCogOffsetY() { return cogOffsetY; }

    public void setSelected(boolean selected) {
        this.selected = selected;
        redraw();
    }

    public double getPixelsPerMm() {
        double minDim = Math.min(getWidth(), getHeight());
        return (minDim * 0.28) / 80.0; // maps ~80mm to 28% of canvas
    }

    public void redraw() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) return;

        GraphicsContext gc = getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        // Dark blueprint backing
        gc.setFill(showGrid ? Theme.BLUEPRINT_BG : Color.web("#0B0B0B"));
        gc.fillRect(0, 0, w, h);

        if (showGrid) {
            drawGrid(gc, w, h);
        }

        double cx = w / 2.0;
        double cy = h / 2.0;
        double scale = Math.min(w, h) * (showGrid ? 0.34 : 0.39);

        // Compute normalized motor positions (FL, FR, RL, RR) in range [-1..1]
        double[][] motors = getMotorCoords(frameType);

        double[][] pts = new double[4][2];
        for (int i = 0; i < 4; i++) {
            pts[i][0] = cx + motors[i][0] * scale;
            pts[i][1] = cy + motors[i][1] * scale;
        }

        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineJoin(StrokeLineJoin.ROUND);

        // Draw faint center axes
        gc.setStroke(Color.web(showGrid ? "#262626" : "#1C1C1C"));
        gc.setLineWidth(0.8);
        gc.setLineDashes(3, 4);
        gc.strokeLine(cx, showGrid ? 14 : 6, cx, h - (showGrid ? 14 : 6));
        gc.strokeLine(showGrid ? 14 : 6, cy, w - (showGrid ? 14 : 6), cy);
        gc.setLineDashes((double[]) null);

        // Draw frame-specific structural geometry
        Color lineColor = selected ? Theme.PRIMARY : (showGrid ? Theme.PRIMARY : Color.web("#C8C8C8"));
        Color dimColor = showGrid ? Color.web("#666666") : Color.web("#525252");

        if (frameType == FrameType.CINEWHOOP) {
            drawCinewhoopDucts(gc, pts, scale, lineColor);
        }

        // Draw arm struts
        drawArms(gc, cx, cy, pts, scale, lineColor, showGrid);

        // Draw center fuselage plate
        drawCenterPlate(gc, cx, cy, scale, lineColor, showGrid);

        // Draw motors and propellers
        drawMotorsAndProps(gc, pts, scale, lineColor, dimColor, showGrid);

        // Draw forward direction arrow (top / nose)
        drawNoseIndicator(gc, cx, cy - scale * (frameType == FrameType.CINEWHOOP ? 0.62 : 0.72), showGrid);

        // Optional dimensions overlay
        if (showDimensions) {
            drawDimensionsOverlay(gc, cx, cy, pts, w, h);
        }

        // Optional CoG crosshair marker
        if (showCogMarker) {
            drawCogCrosshair(gc, cx, cy, w, h);
        }

        // Corner blueprint registration ticks (only on detailed grid mode)
        if (showGrid) {
            drawCornerTicks(gc, w, h);
            drawScaleLegend(gc, w, h);
        }
    }

    private double[][] getMotorCoords(FrameType type) {
        // Order: FL, FR, RL, RR (negative Y is front/up)
        return switch (type) {
            case TRUE_X -> new double[][]{
                    {-0.68, -0.68}, {0.68, -0.68},
                    {-0.68, 0.68},  {0.68, 0.68}
            };
            case STRETCHED_X -> new double[][]{
                    {-0.54, -0.78}, {0.54, -0.78},
                    {-0.54, 0.78},  {0.54, 0.78}
            };
            case WIDE_X -> new double[][]{
                    {-0.82, -0.58}, {0.82, -0.58},
                    {-0.58, 0.68},  {0.58, 0.68}
            };
            case H_QUAD -> new double[][]{
                    {-0.62, -0.74}, {0.62, -0.74},
                    {-0.62, 0.74},  {0.62, 0.74}
            };
            case CINEWHOOP -> new double[][]{
                    {-0.52, -0.50}, {0.52, -0.50},
                    {-0.52, 0.50},  {0.52, 0.50}
            };
            case LONG_RANGE -> new double[][]{
                    {-0.86, -0.64}, {0.86, -0.64},
                    {-0.80, 0.70},  {0.80, 0.70}
            };
        };
    }

    private void drawGrid(GraphicsContext gc, double w, double h) {
        double minor = 20.0;
        double major = 80.0;

        gc.setLineWidth(0.75);
        gc.setStroke(Theme.GRID_MINOR);
        for (double x = (w / 2.0) % minor; x < w; x += minor) {
            gc.strokeLine(x, 0, x, h);
        }
        for (double y = (h / 2.0) % minor; y < h; y += minor) {
            gc.strokeLine(0, y, w, y);
        }

        gc.setStroke(Theme.GRID_MAJOR);
        gc.setLineWidth(1.0);
        for (double x = (w / 2.0) % major; x < w; x += major) {
            gc.strokeLine(x, 0, x, h);
        }
        for (double y = (h / 2.0) % major; y < h; y += major) {
            gc.strokeLine(0, y, w, y);
        }
    }

    private void drawArms(GraphicsContext gc, double cx, double cy, double[][] pts,
                          double scale, Color color, boolean detailed) {
        double armWidth = detailed ? Math.max(8, scale * 0.12) : Math.max(4, scale * 0.15);

        gc.setStroke(color);
        gc.setLineWidth(detailed ? 1.4 : 1.15);

        if (frameType == FrameType.H_QUAD) {
            // H-Quad: two horizontal rails connected to central vertical body
            double frontY = pts[0][1];
            double rearY = pts[2][1];
            gc.strokeLine(pts[0][0], frontY, pts[1][0], frontY);
            gc.strokeLine(pts[2][0], rearY, pts[3][0], rearY);
            // Outer arm outlines
            double half = armWidth * 0.45;
            gc.setStroke(Color.web("#3B3B3B"));
            gc.setLineWidth(0.9);
            gc.strokeLine(pts[0][0], frontY - half, pts[1][0], frontY - half);
            gc.strokeLine(pts[0][0], frontY + half, pts[1][0], frontY + half);
            gc.strokeLine(pts[2][0], rearY - half, pts[3][0], rearY - half);
            gc.strokeLine(pts[2][0], rearY + half, pts[3][0], rearY + half);
            return;
        }

        // Draw double-edge blueprint arm outlines + faint centerline
        for (double[] p : pts) {
            double dx = p[0] - cx;
            double dy = p[1] - cy;
            double len = Math.hypot(dx, dy);
            if (len < 1) continue;
            double nx = -dy / len;
            double ny = dx / len;
            double hw = armWidth * 0.5;

            // Fill subtle dark carbon tone on detailed view
            if (detailed) {
                gc.setFill(Color.web("#111111"));
                double[] xs = {cx + nx * hw, p[0] + nx * hw * 0.72, p[0] - nx * hw * 0.72, cx - nx * hw};
                double[] ys = {cy + ny * hw, p[1] + ny * hw * 0.72, p[1] - ny * hw * 0.72, cy - ny * hw};
                gc.fillPolygon(xs, ys, 4);
            }

            // Outer arm edges
            gc.setStroke(color);
            gc.setLineWidth(detailed ? 1.25 : 1.0);
            gc.strokeLine(cx + nx * hw, cy + ny * hw, p[0] + nx * hw * 0.72, p[1] + ny * hw * 0.72);
            gc.strokeLine(cx - nx * hw, cy - ny * hw, p[0] - nx * hw * 0.72, p[1] - ny * hw * 0.72);

            // Center dashed axis line
            if (detailed) {
                gc.setStroke(Color.web("#444444"));
                gc.setLineWidth(0.75);
                gc.setLineDashes(4, 3);
                gc.strokeLine(cx, cy, p[0], p[1]);
                gc.setLineDashes((double[]) null);
            }
        }
    }

    private void drawCenterPlate(GraphicsContext gc, double cx, double cy, double scale,
                                 Color color, boolean detailed) {
        double pw;
        double ph;
        switch (frameType) {
            case H_QUAD -> { pw = scale * 0.44; ph = scale * 1.48; }
            case STRETCHED_X -> { pw = scale * 0.36; ph = scale * 0.88; }
            case CINEWHOOP -> { pw = scale * 0.46; ph = scale * 0.68; }
            case LONG_RANGE -> { pw = scale * 0.42; ph = scale * 0.96; }
            default -> { pw = scale * 0.40; ph = scale * 0.78; }
        }

        gc.setFill(Color.web("#0D0D0D"));
        gc.fillRect(cx - pw / 2.0, cy - ph / 2.0, pw, ph);

        gc.setStroke(color);
        gc.setLineWidth(detailed ? 1.35 : 1.1);
        gc.strokeRect(cx - pw / 2.0, cy - ph / 2.0, pw, ph);

        if (detailed) {
            // Inner flight controller stack outline (30.5x30.5 style)
            double stack = Math.min(pw, ph) * 0.62;
            gc.setStroke(Color.web("#555555"));
            gc.setLineWidth(0.9);
            gc.strokeRect(cx - stack / 2.0, cy - stack / 2.0, stack, stack);
            double r = 2.0;
            gc.strokeOval(cx - stack / 2.0 + 3, cy - stack / 2.0 + 3, r * 2, r * 2);
            gc.strokeOval(cx + stack / 2.0 - 7, cy - stack / 2.0 + 3, r * 2, r * 2);
            gc.strokeOval(cx - stack / 2.0 + 3, cy + stack / 2.0 - 7, r * 2, r * 2);
            gc.strokeOval(cx + stack / 2.0 - 7, cy + stack / 2.0 - 7, r * 2, r * 2);
        }
    }

    private void drawCinewhoopDucts(GraphicsContext gc, double[][] pts, double scale, Color color) {
        double ductR = scale * 0.42;
        gc.setStroke(Color.web("#3D3D3D"));
        gc.setLineWidth(1.2);
        for (double[] p : pts) {
            gc.strokeOval(p[0] - ductR, p[1] - ductR, ductR * 2, ductR * 2);
        }
        gc.setStroke(color);
        gc.setLineWidth(1.0);
        double innerR = scale * 0.36;
        for (double[] p : pts) {
            gc.strokeOval(p[0] - innerR, p[1] - innerR, innerR * 2, innerR * 2);
        }
    }

    private void drawMotorsAndProps(GraphicsContext gc, double[][] pts, double scale,
                                    Color color, Color propColor, boolean detailed) {
        double motorR = detailed ? scale * 0.12 : scale * 0.13;
        double propR = switch (frameType) {
            case CINEWHOOP -> scale * 0.32;
            case LONG_RANGE -> scale * 0.38;
            default -> scale * 0.34;
        };

        String[] labels = {"M4 FL", "M2 FR", "M3 RL", "M1 RR"};
        for (int i = 0; i < 4; i++) {
            double x = pts[i][0];
            double y = pts[i][1];

            // Dashed propeller sweep circle
            gc.setStroke(propColor);
            gc.setLineWidth(detailed ? 0.95 : 0.75);
            gc.setLineDashes(detailed ? new double[]{4, 4} : new double[]{2, 3});
            gc.strokeOval(x - propR, y - propR, propR * 2, propR * 2);
            gc.setLineDashes((double[]) null);

            // Motor bell circle
            gc.setFill(Color.web("#0A0A0A"));
            gc.fillOval(x - motorR, y - motorR, motorR * 2, motorR * 2);
            gc.setStroke(color);
            gc.setLineWidth(detailed ? 1.35 : 1.0);
            gc.strokeOval(x - motorR, y - motorR, motorR * 2, motorR * 2);

            // Inner motor shaft dot
            double shaftR = Math.max(1.8, motorR * 0.25);
            gc.setFill(color);
            gc.fillOval(x - shaftR, y - shaftR, shaftR * 2, shaftR * 2);

            if (detailed) {
                gc.setFill(Theme.SECONDARY);
                gc.setFont(Font.font("Consolas", 9.5));
                gc.setTextAlign(i % 2 == 0 ? TextAlignment.RIGHT : TextAlignment.LEFT);
                double lx = i % 2 == 0 ? x - motorR - 10 : x + motorR + 10;
                double ly = i < 2 ? y - motorR - 4 : y + motorR + 12;
                gc.fillText(labels[i], lx, ly);
            }
        }
    }

    private void drawNoseIndicator(GraphicsContext gc, double cx, double noseY, boolean detailed) {
        double s = detailed ? 6.0 : 3.5;
        gc.setStroke(Theme.PRIMARY);
        gc.setLineWidth(detailed ? 1.3 : 1.0);
        gc.strokeLine(cx, noseY - s, cx - s * 0.75, noseY + s * 0.5);
        gc.strokeLine(cx, noseY - s, cx + s * 0.75, noseY + s * 0.5);
        if (detailed) {
            gc.setFill(Theme.SECONDARY);
            gc.setFont(Font.font("Consolas", 9));
            gc.setTextAlign(TextAlignment.CENTER);
            gc.fillText("FWD ▲", cx, noseY - s - 6);
        }
    }

    private void drawDimensionsOverlay(GraphicsContext gc, double cx, double cy,
                                       double[][] pts, double w, double h) {
        gc.setFont(Font.font("Consolas", 10));
        gc.setTextAlign(TextAlignment.CENTER);

        // Diagonal line (FL -> RR)
        gc.setStroke(Color.web("#7A7A7A"));
        gc.setLineWidth(0.9);
        gc.setLineDashes(3, 3);
        gc.strokeLine(pts[0][0], pts[0][1], pts[3][0], pts[3][1]);
        gc.setLineDashes((double[]) null);

        if (!dimDiagonal.isEmpty()) {
            gc.setFill(Theme.BLUEPRINT_BG);
            gc.fillRect(cx - 34, cy - 30, 68, 16);
            gc.setFill(Theme.PRIMARY);
            gc.fillText("D: " + dimDiagonal + "mm", cx, cy - 18);
        }

        // dx top dimension line
        double topY = Math.min(pts[0][1], pts[1][1]) - 36;
        if (topY > 14) {
            gc.setStroke(Color.web("#555555"));
            gc.setLineWidth(0.9);
            gc.strokeLine(pts[0][0], topY, pts[1][0], topY);
            gc.strokeLine(pts[0][0], topY - 4, pts[0][0], topY + 4);
            gc.strokeLine(pts[1][0], topY - 4, pts[1][0], topY + 4);
            if (!dimDx.isEmpty()) {
                gc.setFill(Theme.BLUEPRINT_BG);
                gc.fillRect(cx - 34, topY - 8, 68, 15);
                gc.setFill(Theme.SECONDARY);
                gc.fillText("dx " + dimDx, cx, topY + 3);
            }
        }

        // dy left dimension line
        double leftX = Math.min(pts[0][0], pts[2][0]) - 36;
        if (leftX > 22) {
            gc.setStroke(Color.web("#555555"));
            gc.setLineWidth(0.9);
            gc.strokeLine(leftX, pts[0][1], leftX, pts[2][1]);
            gc.strokeLine(leftX - 4, pts[0][1], leftX + 4, pts[0][1]);
            gc.strokeLine(leftX - 4, pts[2][1], leftX + 4, pts[2][1]);
            if (!dimDy.isEmpty()) {
                gc.save();
                gc.translate(leftX - 10, cy);
                gc.rotate(-90);
                gc.setFill(Theme.SECONDARY);
                gc.fillText("dy " + dimDy, 0, 3);
                gc.restore();
            }
        }
    }

    private void drawCogCrosshair(GraphicsContext gc, double cx, double cy, double w, double h) {
        double ppm = getPixelsPerMm();
        double gx = cx + cogOffsetX * ppm;
        double gy = cy + cogOffsetY * ppm;

        // Clamp inside visible frame
        gx = Math.max(24, Math.min(w - 24, gx));
        gy = Math.max(24, Math.min(h - 24, gy));

        // Offset vector from geometric center if moved
        if (Math.hypot(cogOffsetX, cogOffsetY) > 0.5) {
            gc.setStroke(Color.web("#666666"));
            gc.setLineWidth(1.0);
            gc.setLineDashes(3, 3);
            gc.strokeLine(cx, cy, gx, gy);
            gc.setLineDashes((double[]) null);
        }

        // Outer reticle ring
        gc.setStroke(Theme.PRIMARY);
        gc.setLineWidth(1.25);
        gc.strokeOval(gx - 14, gy - 14, 28, 28);

        // Inner dashed ring
        gc.setStroke(Theme.SECONDARY);
        gc.setLineWidth(0.8);
        gc.setLineDashes(2, 2);
        gc.strokeOval(gx - 22, gy - 22, 44, 44);
        gc.setLineDashes((double[]) null);

        // Crosshair arms
        gc.setStroke(Theme.PRIMARY);
        gc.setLineWidth(1.2);
        gc.strokeLine(gx - 28, gy, gx - 6, gy);
        gc.strokeLine(gx + 6, gy, gx + 28, gy);
        gc.strokeLine(gx, gy - 28, gx, gy - 6);
        gc.strokeLine(gx, gy + 6, gx, gy + 28);

        // Center CoG dot
        gc.setFill(Theme.PRIMARY);
        gc.fillOval(gx - 3.5, gy - 3.5, 7, 7);

        // CoG badge label
        gc.setFill(Theme.BLUEPRINT_BG);
        gc.fillRect(gx + 18, gy - 26, 46, 15);
        gc.setStroke(Color.web("#4A4A4A"));
        gc.setLineWidth(0.8);
        gc.strokeRect(gx + 18, gy - 26, 46, 15);
        gc.setFill(Theme.PRIMARY);
        gc.setFont(Font.font("Consolas", 9.5));
        gc.setTextAlign(TextAlignment.LEFT);
        gc.fillText("CoG", gx + 26, gy - 15);
    }

    private void drawCornerTicks(GraphicsContext gc, double w, double h) {
        double m = 10;
        double len = 10;
        gc.setStroke(Color.web("#4A4A4A"));
        gc.setLineWidth(1.0);
        // Top-left
        gc.strokeLine(m, m, m + len, m);
        gc.strokeLine(m, m, m, m + len);
        // Top-right
        gc.strokeLine(w - m, m, w - m - len, m);
        gc.strokeLine(w - m, m, w - m, m + len);
        // Bottom-left
        gc.strokeLine(m, h - m, m + len, h - m);
        gc.strokeLine(m, h - m, m, h - m - len);
        // Bottom-right
        gc.strokeLine(w - m, h - m, w - m - len, h - m);
        gc.strokeLine(w - m, h - m, w - m, h - m - len);
    }

    private void drawScaleLegend(GraphicsContext gc, double w, double h) {
        gc.setFill(Theme.SECONDARY);
        gc.setFont(Font.font("Consolas", 9.5));
        gc.setTextAlign(TextAlignment.LEFT);
        gc.fillText("TOP VIEW // " + frameType.getDisplayName().toUpperCase(), 20, h - 18);

        gc.setTextAlign(TextAlignment.RIGHT);
        gc.fillText("GRID: 20px MINOR / 80px MAJOR", w - 20, h - 18);
    }
}
