package org.natmp3.view.utils;

import java.util.Optional;
import java.util.ResourceBundle;

import org.natmp3.config.AppConfig;
import org.natmp3.controller.services.preferences.PreferencesService;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Bounds;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.scene.Node;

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
     * Returns the content for the "About" dialog, including the application
     * version.
     * 
     * @param messages - The resource bundle containing localized messages
     * @return The content for the "About" dialog with the application version
     *         included.
     */
    public static String aboutContent(ResourceBundle messages) {
        return aboutContent(messages, AppConfig.getAppVersion());
    }

    static String aboutContent(ResourceBundle messages, String version) {
        String displayVersion = version == null || version.isBlank()
                ? messages.getString("dialog.about.version_unknown")
                : version;
        return messages.getString("dialog.about.content").replace("{version}", displayVersion);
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
     * Constrains the given context menu to the bounds of the specified owner
     * window.
     * 
     * @param rootMenu
     * @param ownerWindow
     */
    public static void constrainToStage(ContextMenu rootMenu, Window ownerWindow) {
        if (rootMenu == null || ownerWindow == null)
            return;

        ListChangeListener<Window> windowListener = change -> {
            while (change.next()) {
                if (change.wasAdded()) {
                    for (Window w : change.getAddedSubList()) {
                        if (w instanceof ContextMenu popup && isDescendantPopup(popup, rootMenu, ownerWindow)) {
                            attachClampListeners(popup, ownerWindow);
                        }
                    }
                }
            }
        };

        rootMenu.setOnShowing(e -> Window.getWindows().addListener(windowListener));
        rootMenu.setOnHidden(e -> Window.getWindows().removeListener(windowListener));
        attachClampListeners(rootMenu, ownerWindow);
    }

    /**
     * Checks if the given popup window is a descendant of the specified root
     * context menu or owner window.
     * 
     * @param popup       - The popup window to check
     * @param rootMenu    - The root context menu
     * @param ownerWindow - The owner window
     * @return true if the popup is a descendant, false otherwise
     */
    private static boolean isDescendantPopup(PopupWindow popup, ContextMenu rootMenu, Window ownerWindow) {
        Window current = popup.getOwnerWindow();
        while (current != null) {
            if (current == rootMenu || current == ownerWindow) {
                return true;
            }
            current = (current instanceof PopupWindow pw) ? pw.getOwnerWindow() : null;
        }
        return false;
    }

    /**
     * Attaches listeners to the context menu to ensure it stays within the bounds
     * of the owner window.
     * 
     * @param menu        - The context menu to constrain
     * @param ownerWindow - The owner window
     */
    private static void attachClampListeners(ContextMenu menu, Window ownerWindow) {
        Runnable clamp = () -> Platform.runLater(() -> clampPopupToScene(menu, ownerWindow));
        menu.setOnShown(e -> clamp.run());
        menu.widthProperty().addListener((obs, o, n) -> {
            if (menu.isShowing())
                clamp.run();
        });
        menu.heightProperty().addListener((obs, o, n) -> {
            if (menu.isShowing())
                clamp.run();
        });
        if (menu.isShowing()) {
            clamp.run();
        }
    }

    /**
     * Clamps the context menu to the bounds of the owner window's scene.
     * 
     * @param menu        - The context menu to clamp
     * @param ownerWindow - The owner window
     */
    private static void clampPopupToScene(ContextMenu menu, Window ownerWindow) {
        if (menu == null || !menu.isShowing() || ownerWindow == null || !ownerWindow.isShowing())
            return;

        double minX = ownerWindow.getX();
        double minY = ownerWindow.getY();
        double maxX = minX + ownerWindow.getWidth();
        double maxY = minY + ownerWindow.getHeight();

        if (ownerWindow.getScene() != null && ownerWindow.getScene().getRoot() != null) {
            Node root = ownerWindow.getScene().getRoot();
            Bounds bounds = root.localToScreen(root.getBoundsInLocal());
            if (bounds != null) {
                minX = bounds.getMinX();
                minY = bounds.getMinY();
                maxX = bounds.getMaxX();
                maxY = bounds.getMaxY();
            }
        }

        double availW = Math.max(120, maxX - minX);
        double availH = Math.max(80, maxY - minY);

        double w = menu.getWidth() > 0 ? menu.getWidth() : menu.prefWidth(-1);
        double h = menu.getHeight() > 0 ? menu.getHeight() : menu.prefHeight(-1);

        if (w > availW) {
            menu.setMaxWidth(availW);
            w = availW;
        }
        if (h > availH) {
            menu.setMaxHeight(availH);
            h = availH;
        }

        double targetX = Math.max(minX, Math.min(menu.getX(), maxX - w));
        double targetY = Math.max(minY, Math.min(menu.getY(), maxY - h));

        if (Math.abs(targetX - menu.getX()) > 0.5) {
            menu.setX(targetX);
        }
        if (Math.abs(targetY - menu.getY()) > 0.5) {
            menu.setY(targetY);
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