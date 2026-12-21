package com.alientune.ui;

import com.alientune.engine.FftAnalyzer.FftResult;
import com.alientune.engine.StepResponseAnalyzer.StepResult;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

/**
 * Minimalist black-and-white technical blueprint Canvas charts
 * for FFT Noise Spectrum and Step Response comparison.
 */
public final class BlackboxCharts {

    private BlackboxCharts() {}

    /**
     * Renders Roll (white) and Pitch (silver/gray) FFT noise spectrum (dB vs Hz)
     * with dashed peak frequency markers.
     */
    public static class FftSpectrumCanvas extends Canvas {
        private FftResult result;

        public FftSpectrumCanvas(double width, double height) {
            super(width, height);
            redraw();
        }

        public void setResult(FftResult result) {
            this.result = result;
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

            double padL = 42, padR = 16, padT = 26, padB = 28;
            double pw = w - padL - padR;
            double ph = h - padT - padB;

            // Grid
            gc.setStroke(Color.web("#1A1A1A"));
            gc.setLineWidth(0.75);
            gc.setFont(Font.font("Consolas", 9));
            for (int f = 0; f <= 500; f += 100) {
                double x = padL + (f / 500.0) * pw;
                gc.strokeLine(x, padT, x, padT + ph);
                gc.setFill(Theme.SECONDARY);
                gc.setTextAlign(TextAlignment.CENTER);
                gc.fillText(f + " Hz", x, h - 10);
            }
            double[] dbTicks = {0, -15, -30, -45};
            for (double db : dbTicks) {
                double y = padT + ((-db) / 55.0) * ph;
                gc.strokeLine(padL, y, padL + pw, y);
                gc.setFill(Theme.SECONDARY);
                gc.setTextAlign(TextAlignment.RIGHT);
                gc.fillText(String.format("%.0f dB", db), padL - 6, y + 3);
            }

            // Border
            gc.setStroke(Theme.BORDER);
            gc.setLineWidth(1.0);
            gc.strokeRect(padL, padT, pw, ph);

            // Title & Legend
            gc.setFill(Theme.PRIMARY);
            gc.setTextAlign(TextAlignment.LEFT);
            gc.fillText("FFT GÜRÜLTÜ SPEKTRUMU (dB / Hz)", padL, 16);
            gc.setTextAlign(TextAlignment.RIGHT);
            gc.setFill(Theme.PRIMARY);
            gc.fillText("── ROLL", w - padR - 72, 16);
            gc.setFill(Color.web("#8A8A8A"));
            gc.fillText("── PITCH", w - padR, 16);

            if (result == null || result.frequenciesHz().length == 0) {
                gc.setFill(Theme.SECONDARY);
                gc.setTextAlign(TextAlignment.CENTER);
                gc.fillText("Blackbox CSV yüklendiğinde spektrum çizilir", padL + pw / 2.0, padT + ph / 2.0);
                return;
            }

            double[] freqs = result.frequenciesHz();
            // Pitch (silver/gray)
            plotCurve(gc, freqs, result.pitchDb(), padL, padT, pw, ph, Color.web("#8A8A8A"), 1.15);
            // Roll (crisp white)
            plotCurve(gc, freqs, result.rollDb(), padL, padT, pw, ph, Theme.PRIMARY, 1.45);

            // Peak markers
            drawPeakMarker(gc, result.rollPeakHz(), padL, padT, pw, ph, Theme.PRIMARY, "R");
            if (Math.abs(result.pitchPeakHz() - result.rollPeakHz()) > 12) {
                drawPeakMarker(gc, result.pitchPeakHz(), padL, padT, pw, ph, Color.web("#9A9A9A"), "P");
            }
        }

        private void plotCurve(GraphicsContext gc, double[] freqs, double[] dbVals,
                               double padL, double padT, double pw, double ph,
                               Color color, double lineWidth) {
            gc.setStroke(color);
            gc.setLineWidth(lineWidth);
            gc.beginPath();
            boolean started = false;
            for (int i = 0; i < freqs.length; i++) {
                double f = freqs[i];
                if (f > 500.0) break;
                double x = padL + (f / 500.0) * pw;
                double y = padT + ((-Math.max(-55.0, Math.min(0.0, dbVals[i]))) / 55.0) * ph;
                if (!started) {
                    gc.moveTo(x, y);
                    started = true;
                } else {
                    gc.lineTo(x, y);
                }
            }
            gc.stroke();
        }

        private void drawPeakMarker(GraphicsContext gc, double peakHz,
                                    double padL, double padT, double pw, double ph,
                                    Color color, String label) {
            if (peakHz <= 0 || peakHz > 500) return;
            double x = padL + (peakHz / 500.0) * pw;
            gc.setStroke(color);
            gc.setLineWidth(0.9);
            gc.setLineDashes(3, 3);
            gc.strokeLine(x, padT, x, padT + ph);
            gc.setLineDashes((double[]) null);

            String text = label + " " + Math.round(peakHz) + "Hz";
            double bw = 54;
            double bx = Math.max(padL + 2, Math.min(padL + pw - bw - 2, x - bw / 2.0));
            gc.setFill(Theme.BG);
            gc.fillRect(bx, padT + 4, bw, 14);
            gc.setStroke(color);
            gc.setLineWidth(0.75);
            gc.strokeRect(bx, padT + 4, bw, 14);
            gc.setFill(color);
            gc.setFont(Font.font("Consolas", 8.5));
            gc.setTextAlign(TextAlignment.CENTER);
            gc.fillText(text, bx + bw / 2.0, padT + 14);
        }
    }

    /**
     * Renders Setpoint (dashed gray) vs actual Gyro response (crisp white).
     */
    public static class StepResponseCanvas extends Canvas {
        private StepResult result;

        public StepResponseCanvas(double width, double height) {
            super(width, height);
            redraw();
        }

        public void setResult(StepResult result) {
            this.result = result;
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

            double padL = 42, padR = 16, padT = 26, padB = 28;
            double pw = w - padL - padR;
            double ph = h - padT - padB;
            double minY = -0.2, maxY = 1.45;

            // Grid
            gc.setStroke(Color.web("#1A1A1A"));
            gc.setLineWidth(0.75);
            gc.setFont(Font.font("Consolas", 9));
            for (int ms = 0; ms <= 160; ms += 40) {
                double x = padL + (ms / 160.0) * pw;
                gc.strokeLine(x, padT, x, padT + ph);
                gc.setFill(Theme.SECONDARY);
                gc.setTextAlign(TextAlignment.CENTER);
                gc.fillText(ms + " ms", x, h - 10);
            }
            for (double v : new double[]{0.0, 0.5, 1.0, 1.25}) {
                double y = padT + ph - ((v - minY) / (maxY - minY)) * ph;
                gc.strokeLine(padL, y, padL + pw, y);
                gc.setFill(Theme.SECONDARY);
                gc.setTextAlign(TextAlignment.RIGHT);
                gc.fillText(String.format("%.2f", v), padL - 6, y + 3);
            }

            gc.setStroke(Theme.BORDER);
            gc.setLineWidth(1.0);
            gc.strokeRect(padL, padT, pw, ph);

            // Title & Legend
            gc.setFill(Theme.PRIMARY);
            gc.setTextAlign(TextAlignment.LEFT);
            String titleText = (result != null && !result.hasRealSteps())
                    ? "STEP RESPONSE (ÖRNEK EĞRİ)"
                    : "STEP RESPONSE (SETPOINT vs GYRO)";
            gc.fillText(titleText, padL, 16);
            gc.setTextAlign(TextAlignment.RIGHT);
            gc.setFill(Color.web("#7A7A7A"));
            gc.fillText("┄ SETPOINT", w - padR - 68, 16);
            gc.setFill(Theme.PRIMARY);
            gc.fillText("── GYRO", w - padR, 16);

            if (result == null || result.timeMs().length == 0) {
                gc.setFill(Theme.SECONDARY);
                gc.setTextAlign(TextAlignment.CENTER);
                gc.fillText("Blackbox CSV yüklendiğinde tepki eğrisi çizilir", padL + pw / 2.0, padT + ph / 2.0);
                return;
            }

            double[] t = result.timeMs();
            // Setpoint (dashed gray)
            gc.setStroke(Color.web("#7A7A7A"));
            gc.setLineWidth(1.2);
            gc.setLineDashes(4, 3);
            drawSeries(gc, t, result.targetSetpoint(), padL, padT, pw, ph, minY, maxY);
            gc.setLineDashes((double[]) null);

            // Actual Gyro (crisp white)
            gc.setStroke(Theme.PRIMARY);
            gc.setLineWidth(1.6);
            drawSeries(gc, t, result.actualGyro(), padL, padT, pw, ph, minY, maxY);
        }

        private void drawSeries(GraphicsContext gc, double[] t, double[] vals,
                                double padL, double padT, double pw, double ph,
                                double minY, double maxY) {
            gc.beginPath();
            for (int i = 0; i < t.length; i++) {
                double x = padL + (t[i] / 160.0) * pw;
                double clamped = Math.max(minY, Math.min(maxY, vals[i]));
                double y = padT + ph - ((clamped - minY) / (maxY - minY)) * ph;
                if (i == 0) gc.moveTo(x, y);
                else gc.lineTo(x, y);
            }
            gc.stroke();
        }
    }
}
