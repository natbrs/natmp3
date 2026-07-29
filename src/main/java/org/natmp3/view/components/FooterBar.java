package org.natmp3.view.components;

import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.geometry.Insets;
import javafx.stage.Stage;

import org.kordamp.ikonli.javafx.FontIcon;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.view.dialogs.ConfirmationDialog;
import org.natmp3.view.dialogs.FileLockedDialog;
import org.natmp3.view.dialogs.FileNotFoundDialog;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.BiConsumer;

import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

/*
 * FooterBar component for the application.
 */
public class FooterBar {
    private final HBox footer;
    private final Label statusLabel; 

    private final StackPane rightViewport = new StackPane(); 
    private final Pane marqueeLayer = new Pane();            
    private final Text marqueeText1 = new Text();            
    private final Text marqueeText2 = new Text();            

    private AnimationTimer marqueeTimer;                     
    private double x1, x2, textW, viewW;      
    private PauseTransition statusTimer;
    private boolean inBatch = false;

    private static final double GAP = 40.0;                  
    private static final double SPEED = 60.0;                

    private final ConverterController converterController;
    private final Stage primaryStage;
    private final BiConsumer<Stage, Dialog<?>> centerDialogFunction;
    private final Runnable openPreferencesAction;
    private final Button broomButton;
    private final Button settingsButton;
    private final ContextMenu broomMenu;   
    private final ContextMenu settingsMenu;  
    
    /**
     * Constructor for FooterBar
     * 
     * @param converterController - The main controller managing conversions
     * @param primaryStage - The primary stage of the application
     * @param centerDialogFunction - Function to center dialogs
     * @param openPreferencesAction - Action to open preferences dialog
     */
    public FooterBar(ConverterController converterController, Stage primaryStage,
        BiConsumer<Stage, Dialog<?>> centerDialogFunction,
        Runnable openPreferencesAction) {
        this.converterController = converterController;
        this.primaryStage = primaryStage;
        this.centerDialogFunction = centerDialogFunction;
        this.openPreferencesAction = openPreferencesAction;
        
        statusLabel = new Label();
        statusLabel.getStyleClass().add("status-label");

        rightViewport.setMinWidth(180);
        rightViewport.setPrefWidth(220);
        rightViewport.setMaxWidth(280);
        rightViewport.setAlignment(Pos.CENTER_RIGHT);

        marqueeText1.getStyleClass().add("status-text");
        marqueeText2.getStyleClass().add("status-text");
        marqueeLayer.getChildren().setAll(marqueeText1, marqueeText2);
        rightViewport.getChildren().setAll(marqueeLayer);

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(rightViewport.widthProperty());
        clip.heightProperty().bind(rightViewport.heightProperty());
        rightViewport.setClip(clip);

        rightViewport.widthProperty().addListener((obs, o, n) -> restartMarquee());

        // Create context menus
        broomMenu = createBroomMenu();
        settingsMenu = createSettingsMenu();

        // Create buttons using the menus
        broomButton = createBroomButton();
        settingsButton = createSettingsButton();
        
        footer = createFooter();
    }

    /**
     * Creates the broom context menu.
     * 
     * @return ContextMenu - The broom context menu
     */
    private ContextMenu createBroomMenu() {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        ContextMenu menu = new ContextMenu();
        menu.getStyleClass().add("broom-menu");

        String deleteLabel = messages.containsKey("menu.context.delete")
            ? messages.getString("menu.context.delete")
            : "Delete";

        Menu deleteMenu = new Menu(deleteLabel);

        MenuItem deleteFilesItem = new MenuItem(messages.getString("menu.context.delete_files"));
        deleteFilesItem.setOnAction(event -> handleDeleteAllFiles());

        MenuItem clearHistoryItem = new MenuItem(messages.getString("menu.context.clear_history"));
        clearHistoryItem.setOnAction(event -> {
            var history = converterController.getConversionHistory();
            List<String> thumbs = new ArrayList<>();
            for (var e : history) {
                String t = e.getThumbnail();
                if (t != null && !t.isBlank() && t.contains("_thumb.jpg")) thumbs.add(t);
            }
            for (String path : thumbs) {
                try { new File(path).delete(); } catch (Exception ignored) {}
            }
            history.clear();
            converterController.saveConversionHistory();
        });

        String deleteFailedLabel = messages.containsKey("menu.context.delete_failed_conversions")
            ? messages.getString("menu.context.delete_failed_conversions")
            : "Delete failed conversions";
        MenuItem deleteFailedItem = new MenuItem(deleteFailedLabel);
        deleteFailedItem.setOnAction(event -> handleDeleteFailedConversions());

        deleteMenu.getItems().addAll(
            deleteFilesItem,      
            deleteFailedItem,    
            clearHistoryItem   
        );
        menu.getItems().add(deleteMenu);

        return menu;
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
     * Handles the deletion of all files after user confirmation.
     */
    private void handleDeleteAllFiles() {
        var items = converterController.getConversionHistory();
        if (items.isEmpty()) return;

        // Only process completed entries
        List<ConversionEntry> completedEntries = new ArrayList<>();
        for (ConversionEntry e : items) {
            if (e.isCompleted()) completedEntries.add(e);
        }
        if (completedEntries.isEmpty()) return;

        // Separate entries: files that no longer exist vs files that are present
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

        // Notify the user about missing files and remove them from history
        if (!missingEntries.isEmpty()) {
            final List<ConversionEntry> toRemove = new ArrayList<>(missingEntries);
            FileNotFoundDialog.showForDeleteMultiple(primaryStage, toRemove.size(),
                () -> converterController.removeFromHistory(toRemove),
                centerDialogFunction);
        }

        // If no existing-file entries remain, nothing left to delete
        if (existingEntries.isEmpty()) return;

        // Check for file locks before confirmation (Windows Exclusive Flow)
        if (System.getProperty("os.name").toLowerCase().contains("win")) {
            List<String> lockedFilesNames = new ArrayList<>();
            
            // Clear JVM handles before test to avoid false-positives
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
                                if (lock == null) lockDetected = true;
                            }
                        } catch (IOException ioEx) {
                            lockDetected = true;
                        } catch (Exception ex) {
                            lockDetected = true;
                        }
                        
                        if (!lockDetected) {
                            File testBak = new File(f.getParentFile(), "locktest_" + System.currentTimeMillis() + "_" + f.getName());
                            if (f.renameTo(testBak)) {
                                testBak.renameTo(f);
                            } else {
                                lockDetected = true;
                            }
                        }
                        
                        if (lockDetected) lockedFilesNames.add(f.getName());
                    }
                }
            }

            if (!lockedFilesNames.isEmpty()) {
                FileLockedDialog.showLockedWarning(primaryStage, lockedFilesNames, centerDialogFunction);
                return; 
            }
        }

        // Standard flow: confirm then delete only the existing-file entries
        if (ConfirmationDialog.confirmDelete(primaryStage, existingEntries.size(), centerDialogFunction)) {
            converterController.deleteEntries(new ArrayList<>(existingEntries));
        }
    }

    /**
     * Handles deletion of only FAILED conversions (entries + files) after confirmation.
     */
    private void handleDeleteFailedConversions() {
        var allItems = converterController.getConversionHistory();
        if (allItems.isEmpty()) return;

        List<ConversionEntry> failed = new ArrayList<>();
        for (ConversionEntry e : allItems) {
            if (isFailedEntry(e)) {
                failed.add(e);
            }
        }
        if (failed.isEmpty()) return;

        if (ConfirmationDialog.confirmDelete(primaryStage, failed.size(), centerDialogFunction)) {
            converterController.deleteEntries(failed);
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
        if (entry == null) return false;
        String path = entry.getFilePath();
        if (path == null || path.isBlank()) return false;
        File f = new File(path);
        if (!f.exists() && System.getProperty("os.name").toLowerCase().contains("win")) {
            File fallback = converterController.resolveRealFileFallback(f, entry.getTitle());
            if (fallback != null && fallback.exists() && fallback.isFile()) return true;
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
        if (entry == null) return false;

        String title = entry.getTitle();
        if (title != null) {
            String lower = title.trim().toLowerCase();
            if (lower.startsWith("error:") || lower.startsWith("erro:")) {
                return true;
            }
        }

        String errorLogPath = entry.getErrorLogPath();
        if (errorLogPath != null && !errorLogPath.isBlank()) {
            return true;
        }

        return false;
    }
    
    /**
     * Sets the status text and starts the marquee animation.
     * 
     * @param status - The status text to display
     * @return void
     */
    public void setStatus(String status) {
        if (status != null) {
            if (status.startsWith("[[BATCH:START]]")) {
                inBatch = true;
                stopMarquee();
                if (statusTimer != null) statusTimer.stop();
                statusLabel.setText("");
                marqueeText1.setText(""); marqueeText2.setText("");
                return;
            }
            if ("Playlist done!".equals(status)) {
                inBatch = false;
            }
            if (status.startsWith("[[BATCH:DONE]]")) {
                inBatch = false;
                String title = status.substring("[[BATCH:DONE]]".length()).trim();
                status = "Done: " + title;
            }
        }
        if (inBatch) {
            if (!"Playlist done!".equals(status)) {
                if (status == null || !status.contains(":")) return;
                String head = status.substring(0, status.indexOf(':')).trim().toLowerCase();
                if (!"done".equals(head) && !"failed".equals(head)) return;
            }
        }

        stopMarquee();

        if (status == null || status.isBlank()) {
            statusLabel.setText("");
            marqueeText1.setText(""); marqueeText2.setText("");
            if (statusTimer != null) statusTimer.stop();
            return;
        }

        int idx = status.indexOf(':');
        if (idx >= 0) {
            statusLabel.setText(status.substring(0, idx + 1) + " ");
            startMarquee(status.substring(idx + 1).trim());
        } else {
            statusLabel.setText("");
            startMarquee(status);
        }
        if (statusTimer != null) statusTimer.stop();
        statusTimer = new PauseTransition(Duration.seconds(30));
        statusTimer.setOnFinished(e -> {
            statusLabel.setText("");
            marqueeText1.setText(""); marqueeText2.setText("");
            stopMarquee();
        });
        statusTimer.play();
}

    /**
     * Starts the marquee animation with the given text.
     * 
     * @param text - The text to scroll in the marquee
     */
    private void startMarquee(String text) {
        if (text == null || text.isBlank()) return;

        var font = statusLabel.getFont();
        marqueeText1.setFont(font);
        marqueeText2.setFont(font);
        marqueeText1.setText(text);
        marqueeText2.setText(text);

        // Measure text and viewport
        Text measure = new Text(text);
        measure.setFont(font);
        textW = Math.ceil(measure.getLayoutBounds().getWidth());
        double textH = Math.ceil(measure.getLayoutBounds().getHeight());
        viewW = rightViewport.getWidth() > 0 ? rightViewport.getWidth() : rightViewport.getPrefWidth();
        double viewH = rightViewport.getHeight() > 0 ? rightViewport.getHeight() : rightViewport.getPrefHeight();

        if (viewW <= 1) {
            Platform.runLater(() -> startMarquee(text));
            return;
        }

        // Vertically center the text (baseline Y)
        double baselineY = (viewH + textH) / 2.0 - 3.6;
        marqueeText1.setY(baselineY);
        marqueeText2.setY(baselineY);
        marqueeText1.setTranslateY(0);
        marqueeText2.setTranslateY(0);

        // Always animate (even if it fits), to keep behavior consistent
        double distance = Math.max(textW + GAP, viewW + GAP);

        // Start off-screen at left and move to the right
        x1 = -textW;
        x2 = x1 - distance;

        // Stop previous timer (safety) and start a new continuous loop
        stopMarquee();
        long[] last = { System.nanoTime() };
        marqueeTimer = new AnimationTimer() {
            @Override public void handle(long now) {
                double dt = (now - last[0]) / 1_000_000_000.0;
                last[0] = now;

                x1 += SPEED * dt;
                x2 += SPEED * dt;

                if (x1 > viewW) x1 = Math.min(x1, x2) - distance;
                if (x2 > viewW) x2 = Math.min(x1, x2) - distance;

                marqueeText1.setTranslateX(x1);
                marqueeText2.setTranslateX(x2);
            }
        };
        marqueeTimer.start();
    }
    
    /**
     * Updates the button labels based on the provided ResourceBundle.
     * 
     * @param messages - ResourceBundle containing localized strings.
     */
    public void updateLabels(ResourceBundle messages) {
        broomButton.setTooltip(new Tooltip(messages.getString("button.clear")));
        settingsButton.setTooltip(new Tooltip(messages.getString("button.settings")));

        broomMenu.getItems().clear();
        settingsMenu.getItems().clear();

        String deleteLabel = messages.containsKey("menu.context.delete")
            ? messages.getString("menu.context.delete")
            : "Delete";
        Menu deleteMenu = new Menu(deleteLabel);

        MenuItem deleteFilesItem = new MenuItem(messages.getString("menu.context.delete_files"));
        deleteFilesItem.setOnAction(event -> handleDeleteAllFiles());

        MenuItem clearHistoryItem = new MenuItem(messages.getString("menu.context.clear_history"));
        clearHistoryItem.setOnAction(event -> {
            var history = converterController.getConversionHistory();
            List<String> thumbs = new ArrayList<>();
            for (var e : history) {
                String t = e.getThumbnail();
                if (t != null && !t.isBlank() && t.contains("_thumb.jpg")) thumbs.add(t);
            }
            for (String path : thumbs) {
                try { new File(path).delete(); } catch (Exception ignored) {}
            }
            history.clear();
            converterController.saveConversionHistory();
        });

        String deleteFailedLabel = messages.containsKey("menu.context.delete_failed_conversions")
            ? messages.getString("menu.context.delete_failed_conversions")
            : "Delete failed conversions";
        MenuItem deleteFailedItem = new MenuItem(deleteFailedLabel);
        deleteFailedItem.setOnAction(event -> handleDeleteFailedConversions());

        deleteMenu.getItems().addAll(deleteFilesItem, deleteFailedItem, clearHistoryItem);
        broomMenu.getItems().add(deleteMenu);

        MenuItem preferencesItem = new MenuItem(messages.getString("menu.context.preferences"));
        preferencesItem.setOnAction(event -> openPreferencesAction.run());
        settingsMenu.getItems().add(preferencesItem);
    }


    /**
     * Restarts the marquee animation with the current text.
     */
    private void restartMarquee() {
        String current = marqueeText1.getText();
        stopMarquee();
        if (current != null && !current.isBlank()) {
            startMarquee(current);
        }
    }

    /**
     * Creates the footer HBox layout.
     * 
     * @return HBox - The footer layout
     */
    private HBox createFooter() {
        HBox leftControls = new HBox(2, broomButton, settingsButton);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        statusLabel.setTextAlignment(TextAlignment.RIGHT);
        HBox.setMargin(statusLabel, new Insets(0, 2, 0, 0));

        HBox rightBox = new HBox(statusLabel, rightViewport);
        rightBox.setAlignment(Pos.CENTER_RIGHT);

        HBox box = new HBox(leftControls, spacer, rightBox);
        box.getStyleClass().add("footer");
        return box;
    }

    /**
     * Stops the marquee animation.
     */
    private void stopMarquee() {
        if (marqueeTimer != null) {
            marqueeTimer.stop();
            marqueeTimer = null;
        }
        marqueeText1.setTranslateX(0);
        marqueeText2.setTranslateX(0);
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