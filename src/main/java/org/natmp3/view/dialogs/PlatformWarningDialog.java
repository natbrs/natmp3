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

/*
 * Generic warning dialog for platforms that may fail intermittently (403, anti-bot, etc.).
 */
public final class PlatformWarningDialog {

    // Track which platforms have already shown the warning in this session
    private static final Set<String> shownPlatforms =
        Collections.newSetFromMap(new ConcurrentHashMap<>());

    // Private constructor to prevent instantiation
    private PlatformWarningDialog() {}

    /**
     * Shows a warning dialog about platform instability, once per platform per session.
     * 
     * @param owner - the owner stage
     * @param platformName - the platform name (defaults to "Platform" if null/blank)
     * @param centerDialogFunction - function to center the dialog
     */
    public static void showOnce(Stage owner, String platformName,
        BiConsumer<Stage, Dialog<?>> centerDialogFunction) {

        ResourceBundle msg = LanguageConfig.getInstance().getResources();
        String p = (platformName == null || platformName.isBlank())
            ? (msg.containsKey("alert.platform_warning.platform_fallback")
                ? msg.getString("alert.platform_warning.platform_fallback")
                : "Platform")
            : platformName.trim();
        String key = p.toLowerCase();
        if (!shownPlatforms.add(key)) return;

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