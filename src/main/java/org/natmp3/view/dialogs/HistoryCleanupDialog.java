package org.natmp3.view.dialogs;

import java.util.ResourceBundle;
import java.util.function.BiConsumer;
import javafx.scene.control.Alert;
import javafx.scene.control.Dialog;
import javafx.stage.Stage;

import org.natmp3.config.LanguageConfig;
import org.natmp3.view.utils.DialogUtils;

/**
 * Feedback dialogs for history cleanup actions.
 */
public final class HistoryCleanupDialog {

    /**
     * Private constructor to prevent instantiation.
     */
    private HistoryCleanupDialog() {
    }

    /**
     * Shows a dialog indicating that the history is empty.
     *
     * @param owner  The owner stage of the dialog
     * @param center Function to center the dialog on the stage
     */
    public static void showEmpty(Stage owner, BiConsumer<Stage, Dialog<?>> center) {
        show(owner, center, Alert.AlertType.INFORMATION,
                "dialog.history.none.title", "History",
                "dialog.history.none.header", "No conversions",
                "dialog.history.none.body", "There are no conversions in the history.");
    }

    /**
     * Shows a dialog indicating that there are no completed conversions to delete.
     *
     * @param owner  - The owner stage of the dialog
     * @param center - Function to center the dialog on the stage
     */
    public static void showNoneCompleted(Stage owner, BiConsumer<Stage, Dialog<?>> center) {
        show(owner, center, Alert.AlertType.INFORMATION,
                "dialog.history.none.title", "History",
                "dialog.history.none_completed.header", "Nothing to delete",
                "dialog.history.none_completed.body",
                "There are no completed conversions to delete. Conversions still in progress were left untouched.");
    }

    /**
     * Shows a dialog indicating that conversions have been deleted.
     *
     * @param owner  -The owner stage of the dialog
     * @param count  - The number of conversions deleted
     * @param center - Function to center the dialog on the stage
     */
    public static void showDeleted(Stage owner, int count, BiConsumer<Stage, Dialog<?>> center) {
        show(owner, center, Alert.AlertType.INFORMATION,
                "dialog.history.deleted.title", "Conversions deleted",
                "dialog.history.deleted.header", "Conversions deleted successfully",
                "dialog.history.deleted.body", "{0} conversion(s) deleted.",
                count);
    }

    /**
     * Shows a dialog indicating that the history has been cleared.
     *
     * @param owner  - The owner stage of the dialog
     * @param center - Function to center the dialog on the stage
     */
    public static void showCleared(Stage owner, BiConsumer<Stage, Dialog<?>> center) {
        show(owner, center, Alert.AlertType.INFORMATION,
                "dialog.history.cleared.title", "History",
                "dialog.history.cleared.header", "History cleared successfully",
                "dialog.history.cleared.body", "All conversions were removed from the history.");
    }

    /**
     * Shows a dialog indicating that there are no failed conversions.
     *
     * @param owner  - The owner stage of the dialog
     * @param center - Function to center the dialog on the stage
     */
    public static void showNoFailed(Stage owner, BiConsumer<Stage, Dialog<?>> center) {
        show(owner, center, Alert.AlertType.INFORMATION,
                "dialog.history.failed_none.title", "Failed conversions",
                "dialog.history.failed_none.header", "No failed conversions",
                "dialog.history.failed_none.body", "There are no failed conversions in the history.");
    }

    /**
     * Shows a dialog indicating that failed conversions have been deleted.
     *
     * @param owner  - The owner stage of the dialog
     * @param count  - The number of failed conversions deleted
     * @param center - Function to center the dialog on the stage
     */
    public static void showFailedDeleted(Stage owner, int count, BiConsumer<Stage, Dialog<?>> center) {
        show(owner, center, Alert.AlertType.INFORMATION,
                "dialog.history.failed_deleted.title", "Failed conversions",
                "dialog.history.failed_deleted.header", "Failed conversions deleted successfully",
                "dialog.history.failed_deleted.body", "{0} failed conversion(s) deleted.",
                count);
    }

    /**
     * Shows a dialog with the specified parameters.
     *
     * @param owner          - The owner stage of the dialog
     * @param center         - Function to center the dialog on the stage
     * @param type           - The type of alert
     * @param titleKey       - The resource key for the title
     * @param titleFallback  - The fallback title if the resource is not found
     * @param headerKey      - The resource key for the header
     * @param headerFallback - The fallback header if the resource is not found
     * @param bodyKey        - The resource key for the body
     * @param bodyFallback   - The fallback body if the resource is not found
     * @param args           - Arguments to format the body text
     */
    private static void show(Stage owner, BiConsumer<Stage, Dialog<?>> center, Alert.AlertType type,
            String titleKey, String titleFallback,
            String headerKey, String headerFallback,
            String bodyKey, String bodyFallback,
            Object... args) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(type);
        alert.setTitle(text(messages, titleKey, titleFallback));
        alert.setHeaderText(text(messages, headerKey, headerFallback));
        alert.setContentText(format(text(messages, bodyKey, bodyFallback), args));
        if (owner != null) {
            alert.initOwner(owner);
        }
        DialogUtils.applyTheme(alert);
        if (center != null && owner != null) {
            center.accept(owner, alert);
        }
        alert.showAndWait();
    }

    /**
     * Retrieves the text for the specified key from the resource bundle, or returns
     * the fallback if not found.
     *
     * @param messages - The resource bundle containing the messages
     * @param key      - The key for the desired message
     * @param fallback - The fallback text if the key is not found
     * @return The message text
     */
    private static String text(ResourceBundle messages, String key, String fallback) {
        return messages != null && messages.containsKey(key) ? messages.getString(key) : fallback;
    }

    /**
     * Formats the given template string by replacing placeholders with the
     * specified arguments.
     *
     * @param template - The template string containing placeholders like {0}, {1},
     *                 etc.
     * @param args     - The arguments to replace the placeholders
     * @return The formatted string
     */
    private static String format(String template, Object... args) {
        String value = template != null ? template : "";
        for (int i = 0; i < args.length; i++) {
            value = value.replace("{" + i + "}", String.valueOf(args[i]));
        }
        return value;
    }
}