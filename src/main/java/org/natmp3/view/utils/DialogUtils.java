package org.natmp3.view.utils;

import java.util.Optional;

import org.natmp3.controller.services.preferences.PreferencesService;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Utility class for reusable user notifications.
 */
public final class DialogUtils {

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private DialogUtils() {
    }

    /**
     * Centers child window.
     * 
     * @param owner - Owner stage
     * @param child - Child stage
     */
    public static void centerDialog(Stage parent, Stage child) {
        if (parent == null || child == null)
            return;

        double childWidth = child.getWidth() > 0
                ? child.getWidth()
                : (child.getScene() != null ? child.getScene().getWidth() : 0);
        double childHeight = child.getHeight() > 0
                ? child.getHeight()
                : (child.getScene() != null ? child.getScene().getHeight() : 0);

        double x = parent.getX() + (parent.getWidth() - childWidth) / 2;
        double y = parent.getY() + (parent.getHeight() - childHeight) / 2;

        child.setX(x);
        child.setY(y);
    }

    /**
     * Shows the given alert centered on the currently focused stage, if any.
     * 
     * @param alert - The alert to be shown centered on the currently focused stage.
     */
    public static Optional<ButtonType> showCenteredAlert(Alert alert) {
        Stage owner = Stage.getWindows().stream()
                .filter(window -> window instanceof Stage && window.isShowing() && window.isFocused())
                .map(window -> (Stage) window)
                .findFirst()
                .orElseGet(() -> Stage.getWindows().stream()
                        .filter(window -> window instanceof Stage && window.isShowing())
                        .map(window -> (Stage) window)
                        .findFirst()
                        .orElse(null));

        if (owner != null) {
            alert.initOwner(owner);
        }

        alert.setOnShown(e -> {
            if (alert.getDialogPane() != null && alert.getDialogPane().getScene() != null) {
                Window win = alert.getDialogPane().getScene().getWindow();
                if (win instanceof Stage alertStage) {
                    alert.getDialogPane().autosize();

                    if (owner != null) {
                        Platform.runLater(() -> {
                            DialogUtils.centerDialog(owner, alertStage);
                        });
                    }
                }
            }
        });

        return alert.showAndWait();
    }

    /**
     * Applies the current application theme to the given scene.
     * 
     * @param scene - The scene to which the current application theme should be
     *              applied.
     */
    public static void applyTheme(Scene scene) {
        if (scene == null)
            return;
        try {
            PreferencesService prefsService = new PreferencesService();
            scene.getStylesheets().removeIf(url -> url.contains("dark-theme.css"));

            if ("dark".equalsIgnoreCase(prefsService.getAppTheme())) {
                var darkCssUrl = DialogUtils.class.getResource("/styles/dark-theme.css");
                if (darkCssUrl != null) {
                    scene.getStylesheets().add(darkCssUrl.toExternalForm());
                }
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Applies the current application theme to the given alert's scene, if
     * available.
     * 
     * @param alert - The alert whose scene should have the current application
     *              theme applied.
     */
    public static void applyTheme(Alert alert) {
        if (alert != null && alert.getDialogPane() != null) {
            applyTheme(alert.getDialogPane().getScene());
        }
    }

    /**
     * Utility methods to handle null/empty strings
     * 
     * @param v - Input string
     * @return Non-null string (empty if input was null)
     */
    public static String s(String v) {
        return v == null ? "" : v;
    }

    /**
     * Returns a trimmed string, or null if the input is null or empty.
     * 
     * @param v - Input string
     * @return Trimmed string, or null if the input is null or empty.
     */
    public static String n(String v) {
        v = v == null ? "" : v.trim();
        return v.isEmpty() ? null : v;
    }
}