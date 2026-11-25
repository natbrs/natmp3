package org.natmp3.view.dialogs;

import java.util.ResourceBundle;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;
import org.natmp3.config.LanguageConfig;
import org.natmp3.view.utils.DialogUtils;

/**
 * Dialog for handling temporary file cleanup operations, including confirmation, results,
 * and error reporting.
 */
public final class TemporaryCleanupDialog {
    
    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private TemporaryCleanupDialog() {
    }

    /**
     * Shows a confirmation dialog for temporary file cleanup.
     *
     * @param owner - The owner stage for the dialog
     * @param cookiesOnly - Whether only cookies are being cleaned
     * @param count - The number of files to be deleted
     * @param recent - The number of recent files to be considered
     * @return true if the user confirms, false otherwise
     */
    public static boolean confirm(Stage owner, boolean cookiesOnly, int count, int recent) {
        ResourceBundle m = LanguageConfig.getInstance().getResources();
        Alert alert = create(owner, Alert.AlertType.CONFIRMATION);
        alert.setHeaderText(m.getString(cookiesOnly ? "dialog.temp.cookies.confirm" : "dialog.temp.all.confirm"));
        alert.setContentText(m.getString("dialog.temp.confirm.body").replace("{0}", Integer.toString(count))
                + "\n\n" + m.getString("dialog.temp.recent").replace("{0}", Integer.toString(recent)));
        return DialogUtils.showCenteredAlert(alert).filter(button -> button == ButtonType.OK).isPresent();
    }

    /**
     * Shows the result of the temporary file cleanup operation.
     *
     * @param owner  - The owner stage for the dialog
     * @param deleted - The number of files successfully deleted
     * @param failed - The number of files that failed to delete
     * @param recent - The number of recent files considered
     * @param skipped - The number of files skipped
     */
    public static void result(Stage owner, int deleted, int failed, int recent, int skipped) {
        ResourceBundle m = LanguageConfig.getInstance().getResources();
        Alert alert = create(owner, Alert.AlertType.INFORMATION);
        alert.setHeaderText(m.getString("dialog.temp.done"));
        alert.setContentText(m.getString("dialog.temp.result").replace("{0}", Integer.toString(deleted))
                .replace("{1}", Integer.toString(failed)) + "\n\n"
                + m.getString("dialog.temp.recent").replace("{0}", Integer.toString(recent)) + "\n\n"
                + m.getString("dialog.temp.skipped").replace("{0}", Integer.toString(skipped)));
        DialogUtils.showCenteredAlert(alert);
    }

    /**
     * Shows an error dialog if the temporary file cleanup operation fails.
     *
     * @param owner  - The owner stage for the dialog
     * @param detail - The detail message for the error
     */
    public static void error(Stage owner, String detail) {
        ResourceBundle m = LanguageConfig.getInstance().getResources();
        Alert alert = create(owner, Alert.AlertType.ERROR);
        alert.setHeaderText(m.getString("dialog.temp.error"));
        alert.setContentText(detail);
        DialogUtils.showCenteredAlert(alert);
    }

    /**
     * Creates a configured Alert dialog.
     *
     * @param owner  - The owner stage for the dialog
     * @param type   - The type of the alert
     * @return The configured Alert instance
     */
    private static Alert create(Stage owner, Alert.AlertType type) {
        Alert alert = new Alert(type);
        alert.setTitle(LanguageConfig.getInstance().getResources().getString("dialog.temp.title"));
        if (owner != null)
            alert.initOwner(owner);
        DialogUtils.applyTheme(alert);
        return alert;
    }
}
