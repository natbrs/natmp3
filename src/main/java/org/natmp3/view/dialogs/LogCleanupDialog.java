package org.natmp3.view.dialogs;

import java.util.ResourceBundle;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.storage.HistoryService.LogCleanupResult;
import org.natmp3.view.utils.DialogUtils;

/**
 * Dialog for handling log cleanup operations, including confirmation, results,
 * and error reporting.
 */
public final class LogCleanupDialog {

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private LogCleanupDialog() {
    }

    /**
     * Shows a confirmation dialog for log cleanup.
     *
     * @param owner - The owner stage for the dialog
     * @param count - The number of logs to be deleted
     * @param bytes - The total size of the logs to be deleted
     * @return true if the user confirms, false otherwise
     */
    public static boolean confirm(Stage owner, int count, long bytes) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = create(owner, Alert.AlertType.CONFIRMATION, messages.getString("dialog.logs.confirm.header"));
        alert.setContentText(messages.getString("dialog.logs.confirm.body")
                .replace("{0}", String.valueOf(count))
                .replace("{1}", ThumbnailCleanupDialog.formatBytes(bytes)));
        return DialogUtils.showCenteredAlert(alert).filter(type -> type == ButtonType.OK).isPresent();
    }

    /**
     * Shows an information dialog indicating that there are no logs to clean up.
     *
     * @param owner - The owner stage for the dialog
     */
    public static void showNone(Stage owner) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = create(owner, Alert.AlertType.INFORMATION, messages.getString("dialog.logs.none.header"));
        alert.setContentText(messages.getString("dialog.logs.none.body"));
        DialogUtils.showCenteredAlert(alert);
    }

    /**
     * Shows the result of the log cleanup operation.
     *
     * @param owner  - The owner stage for the dialog
     * @param result - The result of the log cleanup operation
     */
    public static void showResult(Stage owner, LogCleanupResult result) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = create(owner, Alert.AlertType.INFORMATION, messages.getString("dialog.logs.done.header"));
        String body = messages.getString("dialog.logs.done.body")
                .replace("{0}", String.valueOf(result.deleted()))
                .replace("{1}", ThumbnailCleanupDialog.formatBytes(result.bytesFreed()));
        if (result.failed() > 0) {
            body += "\n" + messages.getString("dialog.logs.failed").replace("{0}", String.valueOf(result.failed()));
        }
        alert.setContentText(body);
        DialogUtils.showCenteredAlert(alert);
    }

    /**
     * Shows an error dialog if scanning for logs fails.
     *
     * @param owner  - The owner stage for the dialog
     * @param detail - The detail message for the error
     */
    public static void showScanError(Stage owner, String detail) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = create(owner, Alert.AlertType.ERROR, messages.getString("dialog.logs.error.header"));
        alert.setContentText(messages.getString("dialog.logs.error.body") + "\n" + detail);
        DialogUtils.showCenteredAlert(alert);
    }

    /**
     * Creates a configured Alert dialog.
     *
     * @param owner  - The owner stage for the dialog
     * @param type   - The type of the alert
     * @param header - The header text for the alert
     * @return The configured Alert instance
     */
    private static Alert create(Stage owner, Alert.AlertType type, String header) {
        Alert alert = new Alert(type);
        alert.setTitle(LanguageConfig.getInstance().getResources().getString("dialog.logs.title"));
        alert.setHeaderText(header);
        if (owner != null) {
            alert.initOwner(owner);
        }
        DialogUtils.applyTheme(alert);
        return alert;
    }
}
