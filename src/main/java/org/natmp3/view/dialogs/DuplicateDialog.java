package org.natmp3.view.dialogs;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;

import java.text.MessageFormat;
import java.util.ResourceBundle;

import org.natmp3.config.LanguageConfig;
import org.natmp3.view.utils.DialogUtils;

/*
 * DuplicateDialog class to show duplicate conversion warnings.
 */
public final class DuplicateDialog {
    /*
     * Private constructor to prevent instantiation
     */
    private DuplicateDialog() {
    }

    /**
     * Show the duplicate conversion dialog
     * 
     * @param videoTitle      - The title of the video (can be null)
     * @param format          - The format of the conversion
     * @param onOpenDownloads - Callback to open downloads folder
     */
    public static void show(String videoTitle, String format, Runnable onOpenDownloads) {
        ResourceBundle msg = LanguageConfig.getInstance().getResources();

        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(msg.getString("duplicate.title"));
        alert.setHeaderText(msg.getString("duplicate.header"));

        String message = (videoTitle != null && !videoTitle.isBlank())
                ? MessageFormat.format(msg.getString("duplicate.message.withTitle"), videoTitle, format.toUpperCase())
                : MessageFormat.format(msg.getString("duplicate.message.noTitle"), format.toUpperCase());

        alert.setContentText(message);

        ButtonType openFolderBtn = new ButtonType(msg.getString("duplicate.open_folder"));
        ButtonType okBtn = new ButtonType(msg.getString("duplicate.ok"), ButtonBar.ButtonData.OK_DONE);
        alert.getButtonTypes().setAll(openFolderBtn, okBtn);

        DialogUtils.applyTheme(alert);
        DialogUtils.showCenteredAlert(alert).ifPresent(response -> {
            if (response == openFolderBtn && onOpenDownloads != null) {
                onOpenDownloads.run();
            }
        });
    }
}
