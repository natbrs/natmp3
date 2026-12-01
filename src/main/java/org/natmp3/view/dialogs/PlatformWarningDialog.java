package org.natmp3.view.dialogs;

import javafx.scene.control.Alert;
import javafx.scene.control.Dialog;
import javafx.stage.Stage;

import java.text.MessageFormat;
import java.util.Collections;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.preferences.PreferencesService;

/*
 * Generic warning dialog for platforms that may fail intermittently (403, anti-bot, etc.).
 */
public final class PlatformWarningDialog {

    private static final Set<String> activePlatforms = Collections.newSetFromMap(new ConcurrentHashMap<>());

    // Private constructor to prevent instantiation
    private PlatformWarningDialog() {
    }

    /**
     * Shows a warning dialog about platform instability once per platform.
     * 
     * @param owner                - the owner stage
     * @param platformKey          - stable platform identifier
     * @param platformName         - the platform name (defaults to "Platform" if
     *                             null/blank)
     * @param centerDialogFunction - function to center the dialog
     */
    public static void showOnce(Stage owner, String platformKey, String platformName,
            BiConsumer<Stage, Dialog<?>> centerDialogFunction) {

        showOnce(new PreferencesService(), platformKey,
                () -> showWarning(owner, platformName, centerDialogFunction));
    }

    /**
     * Shows a warning dialog about platform instability once per platform.
     * 
     * @param preferences - the preferences service
     * @param platformKey - stable platform identifier
     * @param showWarning - runnable to show the warning dialog
     */
    static void showOnce(PreferencesService preferences, String platformKey, Runnable showWarning) {
        if (preferences.isPlatformWarningShown(platformKey) || !activePlatforms.add(platformKey))
            return;
        try {
            showWarning.run();
            preferences.markPlatformWarningShown(platformKey);
        } finally {
            activePlatforms.remove(platformKey);
        }
    }

    /**
     * Shows the platform warning dialog.
     * 
     * @param owner                - The owner stage
     * @param platformName         - The platform name (defaults to "Platform" if
     *                             null/blank)
     * @param centerDialogFunction - Function to center the dialog
     */
    private static void showWarning(Stage owner, String platformName,
            BiConsumer<Stage, Dialog<?>> centerDialogFunction) {
        ResourceBundle msg = LanguageConfig.getInstance().getResources();
        String p = (platformName == null || platformName.isBlank())
                ? (msg.containsKey("alert.platform_warning.platform_fallback")
                        ? msg.getString("alert.platform_warning.platform_fallback")
                        : "Platform")
                : platformName.trim();
        String title = msg.containsKey("alert.platform_warning.title")
                ? msg.getString("alert.platform_warning.title")
                : msg.getString("alert.platform_warning.fallback.title");
        String headerTpl = msg.containsKey("alert.platform_warning.header")
                ? msg.getString("alert.platform_warning.header")
                : msg.getString("alert.platform_warning.fallback.header");
        String contentTpl = msg.containsKey("alert.platform_warning.content")
                ? msg.getString("alert.platform_warning.content")
                : msg.getString("alert.platform_warning.fallback.content");

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(MessageFormat.format(headerTpl, p));
        alert.setContentText(MessageFormat.format(contentTpl, p));

        if (centerDialogFunction != null && owner != null) {
            centerDialogFunction.accept(owner, alert);
        } else if (owner != null) {
            alert.initOwner(owner);
        }

        alert.showAndWait();
    }
}