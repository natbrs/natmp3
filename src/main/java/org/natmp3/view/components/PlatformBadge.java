package org.natmp3.view.components;

import javafx.geometry.Pos;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import org.natmp3.controller.models.MediaPlatform;

/**
 * Small dark badge with the platform icon, drawn over a thumbnail next to the duration label.
 */
public final class PlatformBadge extends StackPane {

    public static final double HEIGHT = 16;
    private static final double ICON_SIZE = HEIGHT - 2;

    private final ImageView iconView = new ImageView();
    private final Tooltip tooltip = new Tooltip();

    /**
     * Creates a new PlatformBadge.
     */
    public PlatformBadge() {
        getStyleClass().add("platform-badge");

        iconView.setFitWidth(ICON_SIZE);
        iconView.setFitHeight(ICON_SIZE);
        iconView.setPreserveRatio(true);
        iconView.setSmooth(true);
        getChildren().add(iconView);

        setAlignment(Pos.CENTER);
        setMinHeight(HEIGHT);
        setPrefHeight(HEIGHT);
        setMaxSize(Region.USE_PREF_SIZE, HEIGHT);
        Tooltip.install(this, tooltip);

        hide();
    }

    /**
     * Shows the badge for a platform. Hides it when there is nothing to show.
     * 
     * @param platform - The media platform to show.
     * @param icon - The icon to display for the platform.
     */
    public void show(MediaPlatform platform, Image icon) {
        if (platform == null || !platform.isKnown() || icon == null) {
            hide();
            return;
        }
        iconView.setImage(icon);
        tooltip.setText(platform.displayName());
        setVisible(true);
        setManaged(true);
    }

    /**
     * Hides the badge.
     */
    public void hide() {
        iconView.setImage(null);
        setVisible(false);
        setManaged(false);
    }
}