package org.natmp3.view.cells.support;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.animation.Animation;
import javafx.scene.control.Label;
import javafx.util.Duration;

/**
 * LoadingDots is a utility class for animating a label with a loading
 * indicator.
 */
public final class LoadingDots {

    private static final String[] DOTS = { ".", "..", "..." };

    private final Label label;
    private final Timeline timeline;
    private String baseText = "Loading";
    private int step = 0;

    /**
     * Constructs a LoadingDots instance for the specified label.
     *
     * @param label - The label to animate with loading dots
     */
    public LoadingDots(Label label) {
        this.label = label;
        this.timeline = new Timeline(new KeyFrame(Duration.millis(450), e -> tick()));
        this.timeline.setCycleCount(Timeline.INDEFINITE);
    }

    /**
     * Sets the base text for the loading indicator.
     *
     * @param baseText - The base text to display before the dots
     */
    public void setBaseText(String baseText) {
        String normalized = (baseText != null && !baseText.isBlank())
                ? baseText.replaceAll("\\.+$", "")
                : "Loading";
        if (!normalized.equals(this.baseText)) {
            this.baseText = normalized;
            this.step = 0;
        }
        applyText();
    }

    /**
     * Starts the loading dots animation.
     */
    public void start() {
        applyText();
        if (timeline.getStatus() != Animation.Status.RUNNING) {
            timeline.play();
        }
    }

    /**
     * Stops the loading dots animation and resets the step counter.
     */
    public void stop() {
        timeline.stop();
        step = 0;
    }

    /**
     * Advances the loading dots animation by one step.
     */
    private void tick() {
        step = (step + 1) % DOTS.length;
        applyText();
    }

    /**
     * Applies the current text with the appropriate number of dots to the label.
     */
    private void applyText() {
        if (label != null) {
            label.setText(baseText + DOTS[step]);
        }
    }
}