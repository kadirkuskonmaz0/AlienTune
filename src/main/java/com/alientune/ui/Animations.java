package com.alientune.ui;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.util.Duration;

/**
 * Reusable fluid animation utilities for AlienTune.
 * Provides Fade+Slide transitions, directional wizard step transitions,
 * subtle hover elevation, and smooth color/border interpolation.
 */
public final class Animations {
    public static final Interpolator EASE_OUT = Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0);
    public static final Interpolator EASE_IN_OUT = Interpolator.SPLINE(0.4, 0.0, 0.2, 1.0);

    private Animations() {}

    /**
     * Gentle fade + vertical slide used for app launch and modal/card reveals.
     */
    public static ParallelTransition fadeSlideIn(Node node, double fromOffsetY, Duration duration, Duration delay) {
        node.setOpacity(0.0);
        node.setTranslateY(fromOffsetY);

        FadeTransition fade = new FadeTransition(duration, node);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.setInterpolator(EASE_OUT);

        TranslateTransition slide = new TranslateTransition(duration, node);
        slide.setFromY(fromOffsetY);
        slide.setToY(0.0);
        slide.setInterpolator(EASE_OUT);

        ParallelTransition transition = new ParallelTransition(fade, slide);
        if (delay != null && delay.greaterThan(Duration.ZERO)) {
            transition.setDelay(delay);
        }
        transition.play();
        return transition;
    }

    /**
     * Horizontal directional fade + slide used when navigating between wizard steps
     * or switching views.
     */
    public static ParallelTransition slideFadeHorizontal(Node node, double fromOffsetX, Duration duration) {
        return slideFadeHorizontal(node, fromOffsetX, duration, null);
    }

    public static ParallelTransition slideFadeHorizontal(Node node, double fromOffsetX,
                                                         Duration duration, Runnable onFinished) {
        node.setOpacity(0.0);
        node.setTranslateX(fromOffsetX);

        FadeTransition fade = new FadeTransition(duration, node);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.setInterpolator(EASE_OUT);

        TranslateTransition slide = new TranslateTransition(duration, node);
        slide.setFromX(fromOffsetX);
        slide.setToX(0.0);
        slide.setInterpolator(EASE_OUT);

        ParallelTransition transition = new ParallelTransition(fade, slide);
        if (onFinished != null) {
            transition.setOnFinished(e -> onFinished.run());
        }
        transition.play();
        return transition;
    }

    /**
     * Subtle horizontal shake used to draw attention to an invalid input field.
     */
    public static void shake(Node node) {
        Timeline tl = new Timeline(
                new KeyFrame(Duration.millis(0), new KeyValue(node.translateXProperty(), 0)),
                new KeyFrame(Duration.millis(45), new KeyValue(node.translateXProperty(), -6)),
                new KeyFrame(Duration.millis(95), new KeyValue(node.translateXProperty(), 6)),
                new KeyFrame(Duration.millis(145), new KeyValue(node.translateXProperty(), -4)),
                new KeyFrame(Duration.millis(195), new KeyValue(node.translateXProperty(), 3)),
                new KeyFrame(Duration.millis(240), new KeyValue(node.translateXProperty(), 0))
        );
        tl.play();
    }

    /**
     * Exit animation for horizontal transitions or closing overlays.
     */
    public static ParallelTransition slideFadeOut(Node node, double toOffsetX, Duration duration, Runnable onFinished) {
        FadeTransition fade = new FadeTransition(duration, node);
        fade.setToValue(0.0);
        fade.setInterpolator(EASE_IN_OUT);

        TranslateTransition slide = new TranslateTransition(duration, node);
        slide.setToX(toOffsetX);
        slide.setInterpolator(EASE_IN_OUT);

        ParallelTransition transition = new ParallelTransition(fade, slide);
        if (onFinished != null) {
            transition.setOnFinished(e -> onFinished.run());
        }
        transition.play();
        return transition;
    }

    /**
     * Smooth exit animation for window close button (fade out before closing stage).
     */
    public static void fadeOutAndRun(Node node, Duration duration, Runnable onFinished) {
        FadeTransition fade = new FadeTransition(duration, node);
        fade.setFromValue(node.getOpacity());
        fade.setToValue(0.0);
        fade.setInterpolator(EASE_IN_OUT);

        TranslateTransition slide = new TranslateTransition(duration, node);
        slide.setToY(8);
        slide.setInterpolator(EASE_IN_OUT);

        ParallelTransition transition = new ParallelTransition(fade, slide);
        transition.setOnFinished(e -> onFinished.run());
        transition.play();
    }

    /**
     * Subtle hover scale pulse for selectable blueprint cards.
     */
    public static void installHoverLift(Node node, double hoverScale) {
        node.setOnMouseEntered(e -> {
            ScaleTransition st = new ScaleTransition(Duration.millis(150), node);
            st.setToX(hoverScale);
            st.setToY(hoverScale);
            st.setInterpolator(EASE_OUT);
            st.play();
        });
        node.setOnMouseExited(e -> {
            ScaleTransition st = new ScaleTransition(Duration.millis(170), node);
            st.setToX(1.0);
            st.setToY(1.0);
            st.setInterpolator(EASE_OUT);
            st.play();
        });
    }

    /**
     * Smooth background color transition for custom title bar buttons (e.g. close hover red/gray).
     */
    public static void installAnimatedBgHover(Region region, Color normal, Color hover, Duration duration) {
        region.setBackground(solidBg(normal));
        region.hoverProperty().addListener((obs, wasHovered, isHovered) -> {
            Color target = isHovered ? hover : normal;
            Background currentBg = region.getBackground();
            Color start = normal;
            if (currentBg != null && !currentBg.getFills().isEmpty()
                    && currentBg.getFills().get(0).getFill() instanceof Color c) {
                start = c;
            }
            animateBackground(region, start, target, duration);
        });
    }

    public static void animateBackground(Region region, Color from, Color to, Duration duration) {
        javafx.beans.property.ObjectProperty<Color> prop =
                new javafx.beans.property.SimpleObjectProperty<>(from);
        prop.addListener((obs, o, n) -> region.setBackground(solidBg(n)));
        Timeline tl = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(prop, from, EASE_IN_OUT)),
                new KeyFrame(duration, new KeyValue(prop, to, EASE_IN_OUT))
        );
        tl.play();
    }

    /**
     * Smooth border color transition on a Region.
     */
    public static void animateBorderColor(Region region, Color from, Color to, double radius, Duration duration) {
        javafx.beans.property.ObjectProperty<Color> prop =
                new javafx.beans.property.SimpleObjectProperty<>(from);
        prop.addListener((obs, o, n) -> region.setBorder(new Border(new BorderStroke(
                n, BorderStrokeStyle.SOLID, new CornerRadii(radius), new BorderWidths(1)
        ))));
        Timeline tl = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(prop, from, EASE_OUT)),
                new KeyFrame(duration, new KeyValue(prop, to, EASE_OUT))
        );
        tl.play();
    }

    private static Background solidBg(Color color) {
        return new Background(new BackgroundFill(color, CornerRadii.EMPTY, Insets.EMPTY));
    }
}
