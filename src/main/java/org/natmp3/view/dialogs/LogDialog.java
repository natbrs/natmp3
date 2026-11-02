package org.natmp3.view.dialogs;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.nio.file.Files;
import java.util.ResourceBundle;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.view.utils.DialogUtils;

/*
 * Dialog for displaying log information related to a conversion entry.
 */
public final class LogDialog {
    /*
     * Private constructor to prevent instantiation.
     */
    private LogDialog() {}

    /**
     * Shows the log dialog for a specific conversion entry.
     * 
     * @param owner - The owner stage of the dialog
     * @param entry - The ConversionEntry object containing log information
     */
    public static void showForEntry(Stage owner, ConversionEntry entry) {
        String log = entry != null ? (entry.getErrorLog() != null && !entry.getErrorLog().isEmpty()
                ? entry.getErrorLog()
                : readLogFile(entry.getErrorLogPath())) : null;
        show(owner, log, entry, null);
    }

    /**
     * Shows the log dialog with the provided log content and a delete callback.
     * 
     * @param owner - The owner stage of the dialog
     * @param log - The log content to display
     * @param entry - The ConversionEntry object (can be null)
     * @param onDelete - Callback to execute after deletion (can be null)
     */
    public static void show(Stage owner, String log, ConversionEntry entry, Runnable onDelete) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        Stage logStage = new Stage();
        logStage.setTitle(messages.getString("log.window.title"));
        logStage.setResizable(false);

        TextArea logArea = new TextArea(log != null && !log.isEmpty()
                ? log
                : messages.getString("log.empty"));
        logArea.setEditable(false);
        logArea.setWrapText(true);
        logArea.setPrefWidth(600);
        logArea.setPrefHeight(400);

        Button copyBtn = new Button(messages.getString("log.copy"));
        Button deleteBtn = new Button(messages.getString("log.delete"));

        copyBtn.setOnAction(e -> {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            ClipboardContent content = new ClipboardContent();
            content.putString(logArea.getText());
            clipboard.setContent(content);
            String oldText = copyBtn.getText();
            copyBtn.setText(messages.getString("log.copied"));
            new Thread(() -> {
                try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
                Platform.runLater(() -> copyBtn.setText(oldText));
            }).start();
        });

        deleteBtn.setOnAction(e -> {
            if (entry != null && entry.getErrorLogPath() != null && !entry.getErrorLogPath().isEmpty()) {
                File logFile = new File(entry.getErrorLogPath());
                if (logFile.exists()) logFile.delete();
            }
            if (entry != null) {
                entry.setErrorLogPath(null);
                entry.setErrorLog(null);
            }
            if (onDelete != null) {
                Platform.runLater(onDelete);
            }

            logStage.close();
        });

        HBox bottomBar = new HBox(10, copyBtn, deleteBtn);
        bottomBar.setPadding(new Insets(8, 8, 8, 8));
        bottomBar.setAlignment(Pos.CENTER_LEFT);

        VBox root = new VBox(logArea, bottomBar);
        Scene scene = new Scene(root);
        DialogUtils.applyTheme(scene);
        logStage.setScene(scene);
        logStage.setOnShown(e -> DialogUtils.centerDialog(owner, logStage));
        if (owner != null) {
            logStage.initOwner(owner);
            logStage.initModality(Modality.WINDOW_MODAL);
        }
        logStage.show();
        logStage.toFront();
    }

    /**
     * Reads the log file from the given path.
     * 
     * @param path - Path to the log file
     * @return Content of the log file as String
     */
    public static String readLogFile(String path) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        if (path == null) return messages.getString("log.not_available");
        try {
            return new String(Files.readAllBytes(new File(path).toPath()));
        } catch (Exception e) {
            return messages.getString("log.read_error").replace("{0}", e.getMessage());
        }
    }

    /*
     * Shows the log dialog with the provided log content.
     * 
     * @param owner - The owner stage of the dialog
     * @param log - The log content to display
     * @param entry - The ConversionEntry object (can be null)
     */
    public static void show(Stage owner, String log, ConversionEntry entry) {
        show(owner, log, entry, null);
    }
}