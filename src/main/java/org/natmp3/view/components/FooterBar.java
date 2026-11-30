package org.natmp3.view.components;

import javafx.geometry.Side;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

import org.kordamp.ikonli.javafx.FontIcon;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.media.ThumbnailManager;
import org.natmp3.controller.services.preferences.AuthVerificationService;
import org.natmp3.view.cells.error.CellErrorView;
import org.natmp3.view.dialogs.ConfirmationDialog;
import org.natmp3.view.dialogs.FileLockedDialog;
import org.natmp3.view.dialogs.FileNotFoundDialog;
import org.natmp3.view.dialogs.LogCleanupDialog;
import org.natmp3.view.dialogs.HistoryCleanupDialog;
import org.natmp3.view.dialogs.ThumbnailCleanupDialog;
import org.natmp3.view.utils.DialogUtils;
import org.natmp3.view.dialogs.TemporaryCleanupDialog;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.BiConsumer;
import javafx.application.Platform;

/*
 * FooterBar component for the application.
 */
public class FooterBar {
    private final HBox footer;
    private final ConverterController converterController;
    private final Stage primaryStage;
    private final BiConsumer<Stage, Dialog<?>> centerDialogFunction;
    private final Runnable openPreferencesAction;
    private final Button broomButton;
    private final Button settingsButton;
    private final ContextMenu broomMenu;
    private final ContextMenu settingsMenu;
    private final Runnable openAboutAction;
    private final Button helpButton;
    private final ContextMenu helpMenu;

    /**
     * Constructor for FooterBar
     * 
     * @param converterController   - The main controller managing conversions
     * @param primaryStage          - The primary stage of the application
     * @param centerDialogFunction  - Function to center dialogs
     * @param openPreferencesAction - Action to open preferences dialog
     */
    public FooterBar(ConverterController converterController, Stage primaryStage,
            BiConsumer<Stage, Dialog<?>> centerDialogFunction,
            Runnable openPreferencesAction, Runnable openAboutAction) {
        this.converterController = converterController;
        this.primaryStage = primaryStage;
        this.centerDialogFunction = centerDialogFunction;
        this.openPreferencesAction = openPreferencesAction;
        this.openAboutAction = openAboutAction;

        // Create context menus
        broomMenu = createBroomMenu();
        settingsMenu = createSettingsMenu();
        helpMenu = createHelpMenu();

        // Create buttons using the menus
        broomButton = createBroomButton();
        settingsButton = createSettingsButton();
        helpButton = createHelpButton();

        footer = createFooter();
    }

    /**
     * Creates the broom context menu.
     * 
     * @return ContextMenu - The broom context menu
     */
    private ContextMenu createBroomMenu() {
        ContextMenu menu = new ContextMenu();
        menu.getStyleClass().add("broom-menu");
        menu.getItems().setAll(buildBroomMenuItems(LanguageConfig.getInstance().getResources()));
        DialogUtils.constrainToStage(menu, primaryStage);
        return menu;
    }

    /**
     * Builds the list of menu items for the broom context menu.
     * 
     * @param messages - ResourceBundle containing localized messages
     * @return List of menu items for the broom context menu
     */
    private List<MenuItem> buildBroomMenuItems(ResourceBundle messages) {
        MenuItem allConversionsItem = new MenuItem(
                msg(messages, "menu.context.delete_files", "All Conversions"));
        allConversionsItem.setOnAction(event -> handleDeleteAllFiles());

        MenuItem allFailedItem = new MenuItem(
                msg(messages, "menu.context.delete_failed_conversions", "All Failed Conversions"));
        allFailedItem.setOnAction(event -> handleDeleteFailedConversions());

        MenuItem clearHistoryItem = new MenuItem(
                msg(messages, "menu.context.clear_history", "Clear History"));

        clearHistoryItem.setOnAction(event -> handleClearHistory());

        Menu tempFilesMenu = new Menu(
                msg(messages, "menu.context.temp_files", "Temporary Files"));
        MenuItem unusedThumbsItem = new MenuItem(
                msg(messages, "menu.context.delete_unused_thumbnails", "Delete unused thumbnails"));
        unusedThumbsItem.setOnAction(event -> handleDeleteUnusedThumbnails());

        MenuItem unusedLogsItem = new MenuItem(
                msg(messages, "menu.context.delete_unused_logs", "Delete unused logs"));
        unusedLogsItem.setOnAction(event -> handleDeleteUnusedLogs());

        MenuItem cookiesItem = new MenuItem(
                msg(messages, "menu.context.delete_temporary_cookies", "Delete temporary cookies"));
        cookiesItem.setOnAction(event -> handleTemporaryCleanup(true));

        MenuItem allTempItem = new MenuItem(
                msg(messages, "menu.context.delete_unused_temporary", "Delete unused temporary"));
        allTempItem.setOnAction(event -> handleTemporaryCleanup(false));

        tempFilesMenu.getItems().addAll(unusedThumbsItem, unusedLogsItem, cookiesItem, allTempItem);

        return List.of(
                allConversionsItem,
                allFailedItem,
                clearHistoryItem,
                new SeparatorMenuItem(),
                tempFilesMenu);
    }

    /**
     * Retrieves a localized message from the resource bundle, or returns the
     * fallback if not found.
     * 
     * @param messages - ResourceBundle containing localized messages
     * @param key      - The key for the desired message
     * @param fallback - The fallback message if the key is not found
     * @return The localized message or the fallback if not found
     */
    private static String msg(ResourceBundle messages, String key, String fallback) {
        return messages != null && messages.containsKey(key) ? messages.getString(key) : fallback;
    }

    /**
     * Creates the settings context menu.
     * 
     * @return ContextMenu - The settings context menu
     */
    private ContextMenu createSettingsMenu() {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        ContextMenu menu = new ContextMenu();
        menu.getStyleClass().add("settings-menu");
        MenuItem preferencesItem = new MenuItem(messages.getString("menu.context.preferences"));
        preferencesItem.setOnAction(event -> openPreferencesAction.run());
        menu.getItems().add(preferencesItem);
        DialogUtils.constrainToStage(menu, primaryStage);
        return menu;
    }

    /**
     * Creates the broom button with its context menu.
     * 
     * @return Button the broom button
     */
    private Button createBroomButton() {
        Button button = new Button();
        button.setGraphic(new FontIcon("fas-broom"));
        button.getStyleClass().add("broom");
        button.setOnAction(event -> broomMenu.show(button, Side.TOP, 0, 0));
        return button;
    }

    /**
     * Creates the settings button with its context menu.
     * 
     * @return Button the settings button
     */
    private Button createSettingsButton() {
        Button button = new Button();
        button.setGraphic(new FontIcon("fas-cog"));
        button.getStyleClass().add("settings");
        button.setTooltip(new Tooltip("Settings"));
        button.setOnAction(event -> settingsMenu.show(button, Side.TOP, 0, 0));
        return button;
    }

    /**
     * Creates the help button with its context menu.
     * 
     * @return Button the help button
     */
    private ContextMenu createHelpMenu() {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        ContextMenu menu = new ContextMenu();
        menu.getStyleClass().add("help-menu");
        MenuItem aboutItem = new MenuItem(msg(messages, "menu.context.about", "About"));
        aboutItem.setOnAction(event -> handleAbout());
        menu.getItems().add(aboutItem);
        DialogUtils.constrainToStage(menu, primaryStage);
        return menu;
    }

    /**
     * Creates the help button with its context menu.
     * 
     * @return Button the help button
     */
    private Button createHelpButton() {
        Button button = new Button();
        button.setGraphic(new FontIcon("fas-question-circle"));
        button.getStyleClass().add("help");
        button.setOnAction(event -> helpMenu.show(button, Side.TOP, 0, 0));
        return button;
    }

    /**
     * Handles the "About" action, displaying the about dialog.
     */
    private void handleAbout() {
        if (openAboutAction != null) {
            openAboutAction.run();
            return;
        }
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(msg(messages, "dialog.about.title", "About"));
        alert.setHeaderText(msg(messages, "dialog.about.header", "NatMP3"));
        alert.setContentText(msg(messages, "dialog.about.content", "NatMP3 - Multimedia Converter"));
        if (primaryStage != null) {
            alert.initOwner(primaryStage);
        }
        DialogUtils.applyTheme(alert);
        if (centerDialogFunction != null) {
            centerDialogFunction.accept(primaryStage, alert);
        } else {
            DialogUtils.showCenteredAlert(alert);
            return;
        }
        alert.showAndWait();
    }

    /**
     * Handles the clearing of the conversion history.
     */
    private void handleClearHistory() {
        var items = converterController.getConversionHistory();
        if (items == null || items.isEmpty()) {
            HistoryCleanupDialog.showEmpty(primaryStage, centerDialogFunction);
            return;
        }
        converterController.clearHistory();
        HistoryCleanupDialog.showCleared(primaryStage, centerDialogFunction);
    }

    /**
     * Handles the deletion of all files after user confirmation.
     */
    private void handleDeleteAllFiles() {
        var items = converterController.getConversionHistory();
        if (items == null || items.isEmpty()) {
            HistoryCleanupDialog.showEmpty(primaryStage, centerDialogFunction);
            return;
        }
        List<ConversionEntry> completedEntries = new ArrayList<>();
        for (ConversionEntry e : items) {
            if (e.isCompleted()) {
                completedEntries.add(e);
            }
        }
        if (completedEntries.isEmpty()) {
            HistoryCleanupDialog.showNoneCompleted(primaryStage, centerDialogFunction);
            return;
        }
        List<ConversionEntry> missingEntries = new ArrayList<>();
        List<ConversionEntry> existingEntries = new ArrayList<>();
        for (ConversionEntry e : completedEntries) {
            String path = e.getFilePath();
            if (path != null && !path.isBlank() && !isFilePresent(e)) {
                missingEntries.add(e);
            } else {
                existingEntries.add(e);
            }
        }
        if (!missingEntries.isEmpty()) {
            final List<ConversionEntry> toRemove = new ArrayList<>(missingEntries);
            FileNotFoundDialog.showForDeleteMultiple(primaryStage, toRemove.size(),
                    () -> converterController.removeFromHistory(toRemove), centerDialogFunction);
        }
        if (existingEntries.isEmpty()) {
            return;
        }
        if (System.getProperty("os.name").toLowerCase().contains("win")) {
            List<String> lockedFilesNames = new ArrayList<>();
            System.gc();
            for (ConversionEntry entry : existingEntries) {
                if (entry.getFilePath() != null && !entry.getFilePath().isBlank()) {
                    File f = new File(entry.getFilePath());
                    if (!f.exists()) {
                        f = converterController.resolveRealFileFallback(f, entry.getTitle());
                    }
                    if (f.exists() && f.isFile()) {
                        boolean lockDetected = false;
                        try (RandomAccessFile raf = new RandomAccessFile(f, "rw");
                                FileChannel channel = raf.getChannel()) {
                            try (FileLock lock = channel.tryLock()) {
                                if (lock == null) {
                                    lockDetected = true;
                                }
                            }
                        } catch (Exception ex) {
                            lockDetected = true;
                        }
                        if (!lockDetected) {
                            File testBak = new File(f.getParentFile(),
                                    "locktest_" + System.currentTimeMillis() + "_" + f.getName());
                            if (f.renameTo(testBak)) {
                                testBak.renameTo(f);
                            } else {
                                lockDetected = true;
                            }
                        }
                        if (lockDetected) {
                            lockedFilesNames.add(f.getName());
                        }
                    }
                }
            }
            if (!lockedFilesNames.isEmpty()) {
                FileLockedDialog.showLockedWarning(primaryStage, lockedFilesNames, centerDialogFunction);
                return;
            }
        }
        if (ConfirmationDialog.confirmDelete(primaryStage, existingEntries.size(), centerDialogFunction)) {
            int count = existingEntries.size();
            converterController.deleteEntries(new ArrayList<>(existingEntries));
            HistoryCleanupDialog.showDeleted(primaryStage, count, centerDialogFunction);
        }
    }

    /**
     * Handles deletion of only FAILED conversions (entries + files) after
     * confirmation.
     */
    private void handleDeleteFailedConversions() {
        var allItems = converterController.getConversionHistory();
        List<ConversionEntry> failed = new ArrayList<>();
        if (allItems != null) {
            for (ConversionEntry e : allItems) {
                if (isFailedEntry(e)) {
                    failed.add(e);
                }
            }
        }
        if (failed.isEmpty()) {
            HistoryCleanupDialog.showNoFailed(primaryStage, centerDialogFunction);
            return;
        }
        if (ConfirmationDialog.confirmDelete(primaryStage, failed.size(), centerDialogFunction)) {
            int count = failed.size();
            converterController.deleteEntries(failed);
            HistoryCleanupDialog.showFailedDeleted(primaryStage, count, centerDialogFunction);
        }
    }

    /**
     * Checks whether the physical file of a conversion entry exists on disk.
     * Applies the Windows encoding fallback when needed.
     *
     * @param entry - The conversion entry to check
     * @return true if the file exists and is a regular file
     */
    private boolean isFilePresent(ConversionEntry entry) {
        if (entry == null)
            return false;
        String path = entry.getFilePath();
        if (path == null || path.isBlank())
            return false;
        File f = new File(path);
        if (!f.exists() && System.getProperty("os.name").toLowerCase().contains("win")) {
            File fallback = converterController.resolveRealFileFallback(f, entry.getTitle());
            if (fallback != null && fallback.exists() && fallback.isFile())
                return true;
        }
        return f.exists() && f.isFile();
    }

    /**
     * Robust failed-entry detection (Error/Erro in any case + error log fallback).
     * 
     * @param entry - The conversion entry to check
     * @return boolean - True if the entry is considered failed, false otherwise
     */
    private boolean isFailedEntry(ConversionEntry entry) {
        return entry != null && CellErrorView.isFailedEntry(entry);
    }

    /**
     * Updates the button labels based on the provided ResourceBundle.
     * 
     * @param messages - ResourceBundle containing localized strings.
     */
    public void updateLabels(ResourceBundle messages) {
        broomButton.setTooltip(new Tooltip(messages.getString("button.clear")));
        settingsButton.setTooltip(new Tooltip(messages.getString("button.settings")));

        broomMenu.getItems().setAll(buildBroomMenuItems(messages));

        settingsMenu.getItems().clear();
        MenuItem preferencesItem = new MenuItem(messages.getString("menu.context.preferences"));
        preferencesItem.setOnAction(event -> openPreferencesAction.run());
        settingsMenu.getItems().add(preferencesItem);
    }

    /**
     * Handles the deletion of unused thumbnails, including scanning, user
     * confirmation, and cleanup.
     */
    private void handleDeleteUnusedThumbnails() {
        Thread scan = new Thread(() -> {
            List<File> unused = converterController.findUnusedThumbnails();
            Platform.runLater(() -> {
                if (unused.isEmpty()) {
                    ThumbnailCleanupDialog.showNone(primaryStage, centerDialogFunction);
                    return;
                }
                long bytes = unused.stream().mapToLong(File::length).sum();
                if (!ThumbnailCleanupDialog.confirm(primaryStage, unused.size(), bytes, centerDialogFunction)) {
                    return;
                }
                Thread delete = new Thread(() -> {
                    ThumbnailManager.CleanupResult result = converterController.deleteThumbnails(unused);
                    Platform.runLater(
                            () -> ThumbnailCleanupDialog.showResult(primaryStage, result, centerDialogFunction));
                }, "thumbnail-cleanup");
                delete.setDaemon(true);
                delete.start();
            });
        }, "thumbnail-scan");
        scan.setDaemon(true);
        scan.start();
    }

    /**
     * Handles the deletion of unused error logs, including scanning, user
     * confirmation, and cleanup.
     */
    private void handleDeleteUnusedLogs() {
        Thread scan = new Thread(() -> {
            try {
                List<File> unused = converterController.findUnusedLogs();
                Platform.runLater(() -> {
                    if (unused.isEmpty()) {
                        LogCleanupDialog.showNone(primaryStage);
                        return;
                    }
                    long bytes = unused.stream().mapToLong(File::length).sum();
                    if (!LogCleanupDialog.confirm(primaryStage, unused.size(), bytes)) {
                        return;
                    }
                    Thread delete = new Thread(() -> {
                        var result = converterController.deleteUnusedLogs(unused);
                        Platform.runLater(() -> LogCleanupDialog.showResult(primaryStage, result));
                    }, "log-cleanup");
                    delete.setDaemon(true);
                    delete.start();
                });
            } catch (IOException | SecurityException e) {
                System.err.println("[FooterBar] Could not scan error logs: " + e.getMessage());
                Platform.runLater(() -> LogCleanupDialog.showScanError(primaryStage, e.getMessage()));
            }
        }, "log-scan");
        scan.setDaemon(true);
        scan.start();
    }

    /**
     * Handles the cleanup of temporary files, including cookies, thumbnails, and
     * logs.
     * 
     * @param cookiesOnly - If true, only temporary cookies will be considered for
     *                    cleanup
     */
    private void handleTemporaryCleanup(boolean cookiesOnly) {
        Thread scan = new Thread(() -> {
            try {
                var cookieScan = AuthVerificationService.findTemporaryCookies();
                List<File> cookies = cookieScan.eligible();
                List<File> thumbnails = cookiesOnly ? List.of() : converterController.findUnusedThumbnails();
                List<File> logs = cookiesOnly ? List.of() : converterController.findUnusedLogs();
                int count = cookies.size() + thumbnails.size() + logs.size();
                Platform.runLater(() -> {
                    if (!TemporaryCleanupDialog.confirm(primaryStage, cookiesOnly, count, cookieScan.recent()))
                        return;
                    Thread delete = new Thread(() -> {
                        var cookieResult = AuthVerificationService.deleteTemporaryCookies(cookies);
                        var thumbResult = converterController.deleteThumbnails(thumbnails);
                        var logResult = converterController.deleteUnusedLogs(logs);
                        int deleted = cookieResult.deleted() + thumbResult.deleted() + logResult.deleted();
                        int failed = cookieResult.failed() + thumbResult.failed() + logResult.failed();
                        Platform.runLater(() -> TemporaryCleanupDialog.result(primaryStage, deleted, failed,
                                cookieScan.recent(), cookieResult.skipped()));
                    }, "temporary-cleanup");
                    delete.setDaemon(true);
                    delete.start();
                });
            } catch (IOException | SecurityException e) {
                System.err.println("[FooterBar] Could not scan temporary files: " + e.getMessage());
                Platform.runLater(() -> TemporaryCleanupDialog.error(primaryStage, e.getMessage()));
            }
        }, "temporary-scan");
        scan.setDaemon(true);
        scan.start();
    }

    /**
     * Creates the footer HBox layout.
     * 
     * @return HBox - The footer layout
     */
    private HBox createFooter() {
        HBox leftControls = new HBox(2, broomButton, settingsButton, helpButton);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox box = new HBox(leftControls, spacer);
        box.getStyleClass().add("footer");
        return box;
    }

    /**
     * Returns the footer HBox.
     * 
     * @return HBox footer
     */
    public HBox getFooter() {
        return footer;
    }
}