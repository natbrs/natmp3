package org.natmp3.view.dialogs;

import java.util.Locale;
import java.util.ResourceBundle;
import java.util.function.BiConsumer;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.stage.Stage;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.media.ThumbnailManager;
import org.natmp3.view.utils.DialogUtils;

/**
 * Dialogs of the "Delete unused thumbnails" cleanup.
 */
public final class ThumbnailCleanupDialog {

    /**
     * Private constructor to prevent instantiation.
     */
    private ThumbnailCleanupDialog() {
    }

    /**
     * Asks the user to confirm the deletion.
     * 
     * @param owner  - The owner stage for the dialog
     * @param count  - The number of thumbnails to be deleted
     * @param bytes  - The total size of the thumbnails to be deleted
     * @param center - A BiConsumer to center the dialog relative to the owner
     * @return true if the user confirmed
     */
    public static boolean confirm(Stage owner, int count, long bytes, BiConsumer<Stage, Dialog<?>> center) {
        ResourceBundle m = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(text(m, "dialog.thumbs.title", "Unused thumbnails"));
        alert.setHeaderText(text(m, "dialog.thumbs.confirm.header", "Delete unused thumbnails?"));
        alert.setContentText(text(m, "dialog.thumbs.confirm.body",
                "{0} thumbnail(s) ({1}) not used by any conversion in the history will be deleted.")
                .replace("{0}", String.valueOf(count))
                .replace("{1}", formatBytes(bytes)));
        if (owner != null) {
            alert.initOwner(owner);
        }
        DialogUtils.applyTheme(alert);
        return DialogUtils.showCenteredAlert(alert)
                .filter(type -> type == ButtonType.OK)
                .isPresent();
    }

    /**
     * Tells the user there is nothing to clean.
     * 
     * @param owner  - The owner stage for the dialog
     * @param center - A BiConsumer to center the dialog relative to the owner
     */
    public static void showNone(Stage owner, BiConsumer<Stage, Dialog<?>> center) {
        ResourceBundle m = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(text(m, "dialog.thumbs.title", "Unused thumbnails"));
        alert.setHeaderText(text(m, "dialog.thumbs.none.header", "Nothing to clean"));
        alert.setContentText(text(m, "dialog.thumbs.none.body", "There are no unused thumbnails."));
        if (owner != null) {
            alert.initOwner(owner);
        }
        DialogUtils.applyTheme(alert);
        DialogUtils.showCenteredAlert(alert);
    }

    /**
     * Shows what the cleanup did.
     * 
     * @param owner  - The owner stage for the dialog
     * @param result - The result of the cleanup operation
     * @param center - A BiConsumer to center the dialog relative to the owner
     */
    public static void showResult(Stage owner, ThumbnailManager.CleanupResult result,
            BiConsumer<Stage, Dialog<?>> center) {
        ResourceBundle m = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(text(m, "dialog.thumbs.title", "Unused thumbnails"));
        alert.setHeaderText(text(m, "dialog.thumbs.done.header", "Cleanup finished"));

        String body = text(m, "dialog.thumbs.done.body", "{0} thumbnail(s) deleted, {1} freed.")
                .replace("{0}", String.valueOf(result.deleted()))
                .replace("{1}", formatBytes(result.bytesFreed()));
        if (result.failed() > 0) {
            body += "\n" + text(m, "dialog.thumbs.failed", "{0} could not be deleted (in use).")
                    .replace("{0}", String.valueOf(result.failed()));
        }
        alert.setContentText(body);
        if (owner != null) {
            alert.initOwner(owner);
        }
        DialogUtils.applyTheme(alert);
        DialogUtils.showCenteredAlert(alert);
    }

    /**
     * Retrieves a localized message from the resource bundle, or returns the
     * fallback if not found.
     * 
     * @param bundle   - ResourceBundle containing localized messages
     * @param key      - The key for the desired message
     * @param fallback - The fallback message if the key is not found
     * @return The localized message or the fallback if not found
     */
    private static String text(ResourceBundle bundle, String key, String fallback) {
        return bundle != null && bundle.containsKey(key) ? bundle.getString(key) : fallback;
    }

    /**
     * Formats a byte count into a human-readable string with appropriate units.
     * 
     * @param bytes - The number of bytes to format
     * @return A human-readable string representing the byte count
     */
    static String formatBytes(long bytes) {
        if (bytes < 1024)
            return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024)
            return String.format(Locale.ROOT, "%.1f KB", kb);
        return String.format(Locale.ROOT, "%.1f MB", kb / 1024.0);
    }
}