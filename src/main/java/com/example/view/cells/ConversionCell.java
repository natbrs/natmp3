package com.example.view.cells;

import com.example.controller.ConverterController;
import com.example.controller.models.ConversionEntry;
import com.example.controller.services.media.MediaFileHelper;
import com.example.config.AppConfig;
import com.example.config.LanguageConfig;
import com.example.view.utils.ImageFx;
import com.example.view.dialogs.LogDialog;
import com.example.view.dialogs.ConfirmationDialog;
import com.example.view.dialogs.EditMetadataDialog;
import com.example.view.utils.MetadataEditor;
import com.example.view.utils.MetadataText;
import com.example.view.utils.OsActions;
import com.example.view.utils.FileSize;

import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import org.kordamp.ikonli.javafx.FontIcon;
import java.io.File;
import java.util.ResourceBundle;
import java.util.function.BiConsumer;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

/*
 * Custom ListCell for displaying ConversionEntry items with metadata and progress. 
 */
public class ConversionCell extends ListCell<ConversionEntry> {
    private final ConverterController converterController;
    private final Stage primaryStage;
    private final BiConsumer<Stage, Dialog<?>> centerDialogFunction;
    private ContextMenu contextMenu;
    private HBox hbox = new HBox(4);
    private ImageView thumbnailView=new ImageView();
    private StackPane thumbnailWrapper=new StackPane(thumbnailView);
    private Label titleLabel=new Label();
    private Label artistLabel=new Label();
    private Label albumLabel=new Label();
    private Label yearLabel=new Label();
    private ProgressBar progressBar=new ProgressBar(0);
    private Label loadingLabel=new Label("Loading...");
    private Button openFolderButton = new Button();
    {
        FontIcon folderIcon = new FontIcon("far-folder-open");
        folderIcon.getStyleClass().add("folder-icon");
        folderIcon.setIconSize(24);
        openFolderButton.setGraphic(folderIcon);
        openFolderButton.getStyleClass().add("folder-btn");
        openFolderButton.setTooltip(new Tooltip(LanguageConfig.getInstance().getString("tooltip.open_folder")));
    }

    private FontIcon titleIcon  = new FontIcon("fas-microphone");
    private FontIcon artistIcon = new FontIcon("fas-user");
    private FontIcon albumIcon  = new FontIcon("fas-compact-disc");
    private FontIcon yearIcon   = new FontIcon("fas-calendar-alt");
    private FontIcon genreIcon  = new FontIcon("fas-headphones");

    private Label titleValue = new Label();
    private Label artistValue = new Label();
    private Label albumValue = new Label();
    private Label yearValue = new Label();
    private Label genreValue = new Label();
    private Label durationLabel = new Label();
    private Label percentLabel = new Label();
    private Label formatLabel = new Label();
    private Label sizeLabel = new Label();
    private Label qualityLabel = new Label();
    private Region sizeSpacer = new Region();
    private HBox sizeBox = new HBox(8, qualityLabel, sizeSpacer, sizeLabel);

    private HBox titleBox = new HBox(6, titleIcon, titleValue);
    private HBox artistBox = new HBox(6, artistIcon, artistValue);
    private HBox albumBox = new HBox(6, albumIcon, albumValue);
    private HBox yearBox = new HBox(6, yearIcon, yearValue);
    private HBox genreBox = new HBox(6, genreIcon, genreValue);

    private VBox rightBox = new VBox();


    /**
     * Constructs a ConversionCell with necessary controllers and stage references.
     *
     * @param converterController - Controller for conversion operations.
     * @param primaryStage - Primary application stage.
     * @param centerDialogFunction - Function to center dialogs on the primary stage.
     */
    public ConversionCell(ConverterController converterController, Stage primaryStage, BiConsumer<Stage, Dialog<?>> centerDialogFunction) {
        super();
        this.converterController = converterController;
        this.primaryStage = primaryStage;
        this.centerDialogFunction = centerDialogFunction;

        // Get resource bundle
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        String unknown = messages.getString("metadata.unknown");

        // Initialize loading label with translation
        loadingLabel.setText(messages.getString("status.loading"));

        titleValue.setText(unknown);
        artistValue.setText(unknown);
        albumValue.setText(unknown);
        yearValue.setText(unknown);

        // React to language changes: refresh loading label, tooltip and rerender current item
        LanguageConfig.getInstance().resourcesProperty().addListener((obs, oldRes, newRes) -> {
            loadingLabel.setText(newRes.getString("status.loading"));
            openFolderButton.setTooltip(new Tooltip(newRes.getString("tooltip.open_folder")));
            ConversionEntry it = getItem();
            if (it != null) updateItem(it, false);
        });

        // Initialize components with translations
        openFolderButton.setTooltip(new Tooltip(messages.getString("tooltip.open_folder")));

        initializeContextMenu();

        // Thumbnail setup
        thumbnailView.setFitHeight(54);
        thumbnailView.setFitWidth(54);
        thumbnailWrapper.setPrefSize(58, 58);
        thumbnailWrapper.setMinSize(58, 58);
        thumbnailWrapper.setMaxSize(58, 58);
        thumbnailWrapper.getStyleClass().add("thumb-wrapper");

        // Duration label setup
        durationLabel.getStyleClass().add("duration-label");
        durationLabel.setVisible(false);
        StackPane.setAlignment(durationLabel, javafx.geometry.Pos.BOTTOM_RIGHT);
        StackPane.setMargin(durationLabel, new javafx.geometry.Insets(0, 1, 1, 0));
        thumbnailWrapper.getChildren().add(durationLabel);

        // Title label setup
        titleLabel.setMinWidth(180);
        titleLabel.setMaxWidth(180);
        titleLabel.setEllipsisString("...");
        titleLabel.setTooltip(new Tooltip());
        titleLabel.setWrapText(false);

        // Artist label setup
        artistLabel.setMinWidth(140);
        artistLabel.setMaxWidth(140);
        artistLabel.setEllipsisString("...");
        artistLabel.setTooltip(new Tooltip());
        artistLabel.setWrapText(false);

        // Album label setup
        albumLabel.setMinWidth(140);
        albumLabel.setMaxWidth(140);
        albumLabel.setEllipsisString("...");
        albumLabel.setTooltip(new Tooltip());
        albumLabel.setWrapText(false);

        // Year label setup
        yearLabel.setMinWidth(0);
        yearLabel.setMaxWidth(Double.MAX_VALUE);

        // Metadata boxes
        VBox leftMeta = new VBox(6, titleBox, artistBox, albumBox);
        VBox rightMeta = new VBox(6, yearBox, genreBox);
        leftMeta.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        rightMeta.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        leftMeta.setPrefWidth(180);
        rightMeta.setPrefWidth(100);

        HBox metadataBox = new HBox(40, leftMeta, rightMeta);
        metadataBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        metadataBox.getStyleClass().add("metadata-box");

        // Spacer and margins
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.SOMETIMES);
        HBox.setMargin(thumbnailWrapper, new javafx.geometry.Insets(6, 0, 6, 10));
        HBox.setMargin(openFolderButton, new javafx.geometry.Insets(0, 12, 0, 0));

        // Format label
        formatLabel.getStyleClass().add("format-label");
        formatLabel.setMinWidth(32);
        formatLabel.setMaxWidth(48);
        formatLabel.setAlignment(javafx.geometry.Pos.BOTTOM_LEFT);

        // Size & Quality labels
        sizeLabel.getStyleClass().add("format-label");
        sizeLabel.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        qualityLabel.getStyleClass().add("format-label");
        qualityLabel.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        qualityLabel.setMinWidth(Region.USE_PREF_SIZE);
        qualityLabel.setTranslateY(0);
        sizeBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        HBox.setHgrow(sizeSpacer, Priority.ALWAYS);
        sizeBox.setSpacing(4);
        VBox.setMargin(sizeBox, new javafx.geometry.Insets(6, 0, 0, -8));

        // Right box setup (openFolderButton + formatLabel)
        rightBox.getChildren().clear();
        rightBox.getChildren().addAll(openFolderButton, formatLabel);
        rightBox.setAlignment(javafx.geometry.Pos.BOTTOM_LEFT);
        VBox.setMargin(openFolderButton, new javafx.geometry.Insets(0, 0, 0, 0));
        VBox.setMargin(formatLabel, new javafx.geometry.Insets(2, 0, 0, 0));

        // Main HBox setup
        hbox.getChildren().clear();
        hbox.getChildren().addAll(thumbnailWrapper, metadataBox, spacer, rightBox);
        hbox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        // Open folder button action
        openFolderButton.setOnAction(event -> {
            ConversionEntry item = getItem();
            if (item != null && item.isCompleted()) {
                handleOpenFolder(item);
            }
        });

        // Icon sizes
        titleIcon.setIconSize(14);
        artistIcon.setIconSize(14);
        albumIcon.setIconSize(14);
        yearIcon.setIconSize(14);
        genreIcon.setIconSize(14);

        // Style classes for values
        titleValue.getStyleClass().add("meta-label");
        artistValue.getStyleClass().add("meta-label");
        albumValue.getStyleClass().add("meta-label");
        yearValue.getStyleClass().add("meta-label-year");
        genreValue.getStyleClass().add("meta-label-genre");

        // Style classes for boxes
        titleBox.getStyleClass().add("meta-box");
        artistBox.getStyleClass().add("meta-box");
        albumBox.getStyleClass().add("meta-box");
        yearBox.getStyleClass().add("meta-box-year");
        albumBox.getStyleClass().add("meta-box");
        genreBox.getStyleClass().add("meta-box-genre");
        rightMeta.getStyleClass().add("meta-col-right");

        // Percent label style
        percentLabel.getStyleClass().add("percent-label");
        percentLabel.setMouseTransparent(true);

        // Set context menu event handler
        this.setOnContextMenuRequested(event -> {
            if (!this.isEmpty()) {
                ConversionEntry entry = this.getItem();
                updateContextMenu(entry);
                if (!contextMenu.getItems().isEmpty()) {
                    contextMenu.show(this, event.getScreenX(), event.getScreenY());
                }
                event.consume();
            }
        });

        // Make fields editable on double click
        MetadataEditor.makeEditable(titleValue,
            () -> { ConversionEntry e = getItem(); return e != null ? e.getTitle() : null; },
            newVal -> commitEditField("title", newVal)
        );
        MetadataEditor.makeEditable(artistValue,
            () -> { ConversionEntry e = getItem(); return e != null ? e.getArtist() : null; },
            newVal -> commitEditField("artist", newVal)
        );
        MetadataEditor.makeEditable(albumValue,
            () -> { ConversionEntry e = getItem(); return e != null ? e.getAlbum() : null; },
            newVal -> commitEditField("album", newVal)
        );
        MetadataEditor.makeEditable(yearValue,
            () -> { ConversionEntry e = getItem(); return e != null ? e.getYear() : null; },
            newVal -> commitEditField("year", newVal)
        );
        MetadataEditor.makeEditable(genreValue,
            () -> { ConversionEntry e = getItem(); return e != null ? e.getGenre() : null; },
            newVal -> commitEditField("genre", newVal)
        );
    }

    /**
     * Returns a safe text for metadata fields, replacing null or empty with "Unknown".
     * 
     * @param s - Metadata string.
     * @return Safe metadata text.
     */
    private String safeGet(String s) {
        return MetadataText.textOrUnknown(s);
    }
    
    /**
     * Commits the edited metadata field to the ConversionEntry and updates the metadata.
     * 
     * @param field - Metadata field to update ("title", "artist", "album", "year", "genre").
     * @param newVal - New value for the metadata field.
     * @return void
     */
    private void commitEditField(String field, String newVal) {
        ConversionEntry entry = getItem();
        if (entry == null || converterController == null) return;

        String normalized = (newVal != null) ? newVal.trim() : null;
        if (normalized != null && normalized.isEmpty()) normalized = null;

        switch (field) {
            case "title" -> {
                entry.setTitle(normalized);
                titleValue.setText(safeGet(normalized));
                titleValue.setTooltip(!MetadataText.isMissing(normalized) ? new Tooltip(normalized) : null);
            }
            case "artist" -> {
                entry.setArtist(normalized);
                artistValue.setText(safeGet(normalized));
                artistValue.setTooltip(!MetadataText.isMissing(normalized) ? new Tooltip(normalized) : null);
            }
            case "album" -> {
                entry.setAlbum(normalized);
                albumValue.setText(safeGet(normalized));
                albumValue.setTooltip(!MetadataText.isMissing(normalized) ? new Tooltip(normalized) : null);
            }
            case "year" -> {
                entry.setYear(normalized);
                yearValue.setText(safeGet(normalized));
                yearValue.setTooltip(!MetadataText.isMissing(normalized) ? new Tooltip(normalized) : null);
            }
            case "genre" -> {
                entry.setGenre(normalized);
                genreValue.setText(safeGet(normalized));
                genreValue.setTooltip(!MetadataText.isMissing(normalized) ? new Tooltip(normalized) : null);
            }
            default -> { return; }
        }

        converterController.updateMetadataField(entry, field, normalized, true);

        ListView<ConversionEntry> lv = getListView();
        if (lv != null) lv.refresh();
    }

    /*
     * Initializes the context menu for the cell.
     */
    private void initializeContextMenu() {
        contextMenu = new ContextMenu();
        MenuItem editMeta = new MenuItem(LanguageConfig.getInstance().getString("context.edit_metadata"));
        editMeta.setOnAction(e -> {
            ConversionEntry entry = getItem();
            if (entry == null) return;
        });
    }
    
    /**
     * Updates context menu for the given conversion entry.
     * 
     * @param entry Conversion entry to update menu for.
     */
    private void updateContextMenu(ConversionEntry entry) {
        if (entry == null) return;

        contextMenu.getItems().clear();
        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        // If conversion is in progress
        if (!entry.isCompleted()) {
            MenuItem cancelItem = new MenuItem(messages.getString("context.cancel"));
            cancelItem.setOnAction(e -> {
                if (converterController != null) {
                    converterController.cancelConversion(entry);
                }
            });
            contextMenu.getItems().add(cancelItem);
            return;
        }

        String title = entry.getTitle();
        boolean isError = title != null && (title.startsWith("Error:") || title.startsWith("Erro:"));

        ListView<ConversionEntry> listView = getListView();
        int count = (listView != null && listView.getSelectionModel() != null)
            ? listView.getSelectionModel().getSelectedItems().size()
            : 0;

        if (isError) {
            if (count > 1) {
                boolean allErrors = true;
                if (listView != null && listView.getSelectionModel() != null) {
                    for (ConversionEntry ce : listView.getSelectionModel().getSelectedItems()) {
                        String t = ce.getTitle();
                        if (t == null || !(t.startsWith("Error:") || t.startsWith("Erro:"))) {
                            allErrors = false;
                            break;
                        }
                    }
                }
                if (allErrors) {
                    MenuItem retrySelected = new MenuItem(
                        messages.containsKey("context.retry_selected") ? messages.getString("context.retry_selected") : "Retry conversions"
                    );
                    retrySelected.setOnAction(e -> {
                        var selected = listView.getSelectionModel().getSelectedItems();
                        if (selected != null && !selected.isEmpty()) {
                            for (ConversionEntry ce : new java.util.ArrayList<>(selected)) {
                                handleRetryConversion(ce);
                            }
                        }
                    });

                    MenuItem removeHistoryItem = new MenuItem(messages.getString("context.remove_selected"));
                    removeHistoryItem.setOnAction(e -> handleRemoveMultipleFromHistory(listView));

                    contextMenu.getItems().addAll(retrySelected, removeHistoryItem);
                    return;
                }
            }
            MenuItem retryItem = new MenuItem(messages.getString("context.retry"));
            retryItem.setOnAction(e -> handleRetryConversion(entry));
            MenuItem removeHistoryItem = new MenuItem(messages.getString("context.remove_history"));
            removeHistoryItem.setOnAction(e -> handleRemoveFromHistory(entry));
            contextMenu.getItems().addAll(retryItem, removeHistoryItem);
            return;
        }
        if (count == 1) {
            MenuItem playItem = new MenuItem(messages.getString("context.play"));
            playItem.setOnAction(e -> handlePlayFile(entry));

            MenuItem openFolderItem = new MenuItem(messages.getString("context.open_folder"));
            openFolderItem.setOnAction(e -> handleOpenFolder(entry));

            MenuItem copyUrlItem = new MenuItem(
                messages.containsKey("context.copy_url")
                    ? messages.getString("context.copy_url")
                    : "Copy URL"
            );
            copyUrlItem.setOnAction(e -> handleCopyUrl(entry));

            MenuItem editMetadataItem = new MenuItem(messages.getString("context.edit_metadata"));
            editMetadataItem.setOnAction(ev -> {
                ConversionEntry selected = getItem();
                if (selected == null) return;
                EditMetadataDialog.show(primaryStage, selected, converterController);
                ListView<ConversionEntry> lv = getListView();
                if (lv != null) Platform.runLater(lv::refresh);
            });

            MenuItem retryItem = new MenuItem(messages.getString("context.retry"));
            retryItem.setOnAction(e -> handleRetryConversion(entry));

            MenuItem removeHistoryItem = new MenuItem(messages.getString("context.remove_history"));
            removeHistoryItem.setOnAction(e -> handleRemoveFromHistory(entry));

            MenuItem deleteFileItem = new MenuItem(messages.getString("context.delete"));
            deleteFileItem.setOnAction(e -> handleDeleteFiles(listView.getSelectionModel().getSelectedItems(), 1));

            contextMenu.getItems().addAll(
                playItem,
                openFolderItem,
                copyUrlItem,         
                editMetadataItem,
                retryItem,
                removeHistoryItem,
                deleteFileItem
            );
        } else if (count > 1) {
            // Retry selected (for 2+ items)
            MenuItem retrySelected = new MenuItem(
                messages.containsKey("context.retry_selected") ? messages.getString("context.retry_selected") : "Retry selected"
            );
            retrySelected.setOnAction(e -> {
                var selected = listView.getSelectionModel().getSelectedItems();
                if (selected != null && !selected.isEmpty()) {
                    for (ConversionEntry ce : new java.util.ArrayList<>(selected)) {
                        handleRetryConversion(ce);
                    }
                }
            });

            MenuItem removeHistoryItem = new MenuItem(messages.getString("context.remove_selected"));
            removeHistoryItem.setOnAction(e -> handleRemoveMultipleFromHistory(listView));

            MenuItem deleteFilesItem = new MenuItem(messages.getString("context.delete_multiple"));
            deleteFilesItem.setOnAction(e -> handleDeleteFiles(listView.getSelectionModel().getSelectedItems(), count));

            contextMenu.getItems().addAll(retrySelected, removeHistoryItem, deleteFilesItem);
        }
    }

    /**
     * Handles the deletion of files for the given conversion entries.
     * 
     * @param selectedItems - List of selected ConversionEntry items.
     * @param count - Number of items to delete.
     */
    private void handleDeleteFiles(java.util.List<ConversionEntry> selectedItems, int count) {
        if (selectedItems == null || selectedItems.isEmpty()) return;
        Stage owner = getScene() != null ? (Stage) getScene().getWindow() : primaryStage;
        if (ConfirmationDialog.confirmDelete(owner, count, centerDialogFunction)) {
            converterController.deleteEntries(new java.util.ArrayList<>(selectedItems));
        }
    }

    /**
     * Handles retrying a conversion for the given entry.
     * 
     * @param entry - Conversion entry to retry.
     */
    private void handleRetryConversion(ConversionEntry entry) {
        if (entry == null) return;
        String dir = AppConfig.DEFAULT_DOWNLOAD_DIR;
        try {
            String path = entry.getFilePath();
            if (path != null) {
                File f = new File(path);
                File parent = f.getParentFile();
                if (parent != null && parent.exists()) dir = parent.getAbsolutePath();
            }
        } catch (Exception ignored) {}

        entry.setProgress(0.0);
        entry.setCompleted(false);
        entry.setTitle(LanguageConfig.getInstance().getString("status.loading"));
        entry.setFilePath(null);
        entry.setThumbnail(null);
        showProgressLayout(entry);      
        ListView<ConversionEntry> lv = getListView();
        if (lv != null) lv.refresh();

        if (converterController != null) {
            converterController.retryConversion(entry, dir);
        }
    }

    /**
     * Handles playing the audio file for the given entry.
     *
     * @param entry - Conversion entry to play file for.
     */
    private void handlePlayFile(ConversionEntry entry) {
        if (entry == null || entry.getFilePath() == null) return;
        File file = new File(entry.getFilePath());
        if (file.exists()) {
            try { OsActions.openFile(file); } catch (Exception ignored) {}
        }
    }

    /**
     * Handles opening the folder containing the audio file for the given entry.
     *
     * @param entry - Conversion entry to open folder for.
     */
    private void handleOpenFolder(ConversionEntry entry) {
        if (entry == null || !entry.isCompleted()) return;
        try {
            String path = entry.getFilePath();
            if (path == null) return;
            File file = new File(path);
            if (file.exists()) OsActions.revealInFileManager(file);
        } catch (Exception ignored) {}
    }

    /**
     * Handles removing the entry from history and deleting associated log file.
     *
     * @param entry - Conversion entry to remove.
     */
    private void handleRemoveFromHistory(ConversionEntry entry) {
        if (entry == null) return;
        converterController.removeFromHistory(java.util.Collections.singletonList(entry));
    }

    /**
     * Removes multiple selected entries from history.
     *
     * @param listView - ListView with selected entries.
     */
    private void handleRemoveMultipleFromHistory(ListView<ConversionEntry> listView) {
        if (listView == null) return;
        java.util.List<ConversionEntry> selected = new java.util.ArrayList<>(listView.getSelectionModel().getSelectedItems());
        if (!selected.isEmpty()) {
            converterController.removeFromHistory(selected);
        }
    }

    /**
     * Copies the YouTube URL of the given entry to the system clipboard.
     *
     * @param entry - Conversion entry whose URL will be copied.
     */
    private void handleCopyUrl(ConversionEntry entry) {
        if (entry == null) return;
        String url = entry.getYoutubeUrl();
        if (url == null || url.isBlank()) return;

        ClipboardContent content = new ClipboardContent();
        content.putString(url);
        Clipboard.getSystemClipboard().setContent(content);
    }

    /**
     * Updates the cell item with metadata and handles error display.
     * 
     * @param item - ConversionEntry item
     * @param empty - Whether the cell is empty
     */
    @Override
    protected void updateItem(ConversionEntry item, boolean empty) {
        super.updateItem(item, empty);
        setPadding(javafx.geometry.Insets.EMPTY);

        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        String unknown = messages.getString("metadata.unknown");

        if (empty || item == null) {
            setGraphic(null);
            return;
        }

        if (item.isCompleted()) {
            // Update metadata using the translated 'unknown'
            titleValue.setText(item.getTitle() != null && !item.getTitle().isBlank() ? item.getTitle() : unknown);
            artistValue.setText(item.getArtist() != null && !item.getArtist().isBlank() ? item.getArtist() : unknown);
            albumValue.setText(item.getAlbum() != null && !item.getAlbum().isBlank() ? item.getAlbum() : unknown);
            yearValue.setText(item.getYear() != null && !item.getYear().isBlank() ? item.getYear() : unknown);
            genreValue.setText(item.getGenre() != null && !item.getGenre().isBlank() ? item.getGenre() : unknown);

            // Update the tooltips as well
            titleValue.setTooltip(new Tooltip(item.getTitle() != null && !item.getTitle().isBlank() ? item.getTitle() : unknown));
            artistValue.setTooltip(new Tooltip(item.getArtist() != null && !item.getArtist().isBlank() ? item.getArtist() : unknown));
            albumValue.setTooltip(new Tooltip(item.getAlbum() != null && !item.getAlbum().isBlank() ? item.getAlbum() : unknown));
            yearValue.setTooltip(new Tooltip(item.getYear() != null && !item.getYear().isBlank() ? item.getYear() : unknown));
            genreValue.setTooltip(new Tooltip(item.getGenre() != null && !item.getGenre().isBlank() ? item.getGenre() : unknown));

            // Now detect errors or show normal layout
            String title = item.getTitle();

            // Detect any error
            if (title != null && (title.startsWith("Error:") || title.startsWith("Erro:"))) {
                // Show error layout
                FontIcon errorIcon = new FontIcon("fas-exclamation-circle");
                errorIcon.getStyleClass().add("error-icon");

                Label errorLabel = new Label(title);

                // Verify log
                boolean isCancelled = "Error: Conversion cancelled by user.".equals(title);
                boolean hasLog = !isCancelled && (
                    (item.getErrorLogPath() != null && !item.getErrorLogPath().isEmpty())
                    || (item.getErrorLog() != null && !item.getErrorLog().isEmpty())
                );

                Label viewLogsLabel = null;
                if (hasLog) {
                    viewLogsLabel = new Label(messages.containsKey("label.view_logs") ? messages.getString("label.view_logs") : "View logs");
                    viewLogsLabel.getStyleClass().add("view-logs-link");
                    viewLogsLabel.setOnMouseClicked(e -> {
                        ConversionEntry entry = getItem();
                        if (entry != null) {
                            Stage owner = getScene() != null ? (Stage) getScene().getWindow() : primaryStage;
                            LogDialog.show(
                                owner,
                                entry.getErrorLog() != null && !entry.getErrorLog().isEmpty()
                                    ? entry.getErrorLog()
                                    : LogDialog.readLogFile(entry.getErrorLogPath()),
                                entry,
                                () -> {
                                    entry.setErrorLog(null);
                                    entry.setErrorLogPath(null);
                                    ListView<ConversionEntry> lv = getListView();
                                    if (lv != null) {
                                        if (converterController != null) {
                                            Platform.runLater(() -> {
                                                var history = converterController.getConversionHistory();
                                                int idx = history.indexOf(entry);
                                                if (idx >= 0) {
                                                    history.remove(idx);
                                                    history.add(idx, entry);
                                                }
                                                lv.refresh();
                                                converterController.saveConversionHistory();
                                            });
                                        } else {
                                            Platform.runLater(lv::refresh);
                                        }
                                    }
                                }
                            );
                        }
                    });
                }

                // Retry button 
                Button retryButton = new Button();
                FontIcon retryIcon = new FontIcon("fas-undo-alt");
                retryIcon.setIconSize(32);
                retryButton.setGraphic(retryIcon);
                retryButton.getStyleClass().addAll("folder-btn", "retry-btn");
                retryButton.setTooltip(new Tooltip(LanguageConfig.getInstance().getString("tooltip.retry")));
                retryButton.setFocusTraversable(false);
                retryButton.setOnAction(ev -> {
                    ConversionEntry entry = getItem();
                    if (entry != null) {
                        com.example.controller.ConverterController controller =
                            (com.example.controller.ConverterController) getListView().getProperties().get("controller");
                        if (controller != null) {
                            controller.retryConversion(entry, "downloads");
                            ListView<ConversionEntry> lv = getListView();
                            if (lv != null) {
                                lv.refresh();
                                int idx = lv.getItems().indexOf(entry);
                                if (idx >= 0) lv.scrollTo(idx);
                            }
                        }
                    }
                });
                retryIcon.getStyleClass().add("retry-icon");

                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);

                Region retrySpacer = new Region();
                retrySpacer.setMinWidth(24);

                HBox errorBox;
                if (viewLogsLabel != null) {
                    errorBox = new HBox(10, errorIcon, errorLabel, spacer, viewLogsLabel, retrySpacer, retryButton);
                } else {
                    errorBox = new HBox(10, errorIcon, errorLabel, spacer, retrySpacer, retryButton);
                }
                errorBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                errorBox.setPadding(new javafx.geometry.Insets(0, 0, 0, 24));

                VBox errorVBox = new VBox(errorBox);
                errorVBox.setMinHeight(62);
                errorVBox.setPrefHeight(62);
                errorVBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

                setGraphic(errorVBox);
            } else {
                // No error: show normal layout
                showNormalLayout(item);
            }
        } else {
            // Loading state
            loadingLabel.setText(messages.getString("status.loading"));
            showProgressLayout(item);
        }
    }

    /**
     * Displays the normal layout for successful conversions.
     *
     * @param item - ConversionEntry item
     */
    private void showNormalLayout(ConversionEntry item) {
        // Use MetadataText helpers for consistent "unknown" handling
        String titleText = MetadataText.textOrUnknown(item.getTitle());
        titleValue.setText(titleText);
        titleValue.setTooltip(!MetadataText.isMissing(item.getTitle()) ? new Tooltip(item.getTitle()) : null);

        String artistText = MetadataText.textOrUnknown(item.getArtist());                                // Use o diálogo centralizado para ler/mostrar o log

        artistValue.setText(artistText);
        artistValue.setTooltip(!MetadataText.isMissing(item.getArtist()) ? new Tooltip(item.getArtist()) : null);

        String albumText = MetadataText.textOrUnknown(item.getAlbum());
        albumValue.setText(albumText);
        albumValue.setTooltip(!MetadataText.isMissing(item.getAlbum()) ? new Tooltip(item.getAlbum()) : null);

        String yearText = MetadataText.textOrUnknown(item.getYear());
        yearValue.setText(yearText);
        yearValue.setTooltip(!MetadataText.isMissing(item.getYear()) ? new Tooltip(item.getYear()) : null);

        String genreText = MetadataText.textOrUnknown(item.getGenre());
        genreValue.setMaxWidth(80);
        genreValue.setEllipsisString("...");
        genreValue.setWrapText(false);
        genreValue.setText(genreText);
        genreValue.setTooltip(!MetadataText.isMissing(item.getGenre()) ? new Tooltip(item.getGenre()) : null);

        // Update icon tooltips with metadata (use empty string when missing to avoid null)
        Tooltip.install(titleIcon, new Tooltip(!MetadataText.isMissing(item.getTitle()) ? item.getTitle() : ""));
        Tooltip.install(artistIcon, new Tooltip(!MetadataText.isMissing(item.getArtist()) ? item.getArtist() : ""));
        Tooltip.install(albumIcon, new Tooltip(!MetadataText.isMissing(item.getAlbum()) ? item.getAlbum() : ""));
        Tooltip.install(yearIcon, new Tooltip(!MetadataText.isMissing(item.getYear()) ? item.getYear() : ""));
        Tooltip.install(genreIcon, new Tooltip(!MetadataText.isMissing(item.getGenre()) ? item.getGenre() : ""));

        // Title value style
        titleValue.setStyle("-fx-font-family: 'Noto Sans JP', 'Noto Sans CJK JP', 'Yu Gothic', 'Meiryo', 'Arial Unicode MS', 'sans-serif';");

        // Format (keep in the right block)
        String filePath = item.getFilePath();
        String ext = (filePath != null) ? MediaFileHelper.getFileExtension(filePath) : null;
        formatLabel.setText(ext != null && !ext.isBlank() ? ext.toUpperCase() : "");

        // Quality + Size (quality first)
        String rawQ = item.getQuality();
        String displayQ = formatQualityForCell(rawQ);
        if (displayQ != null && !displayQ.isBlank()) {
            qualityLabel.setText(displayQ);
            qualityLabel.setVisible(true);
            qualityLabel.setTooltip(new Tooltip(displayQ));
        } else {
            qualityLabel.setText("");
            qualityLabel.setVisible(false);
            qualityLabel.setTooltip(null);
        }
        String size = FileSize.sizeForPath(filePath);
        if (size != null && !size.isBlank()) {
            sizeLabel.setText(size);
            sizeLabel.setVisible(true);
            sizeLabel.setTooltip(new Tooltip(size));
        } else {
            sizeLabel.setText("");
            sizeLabel.setVisible(false);
            sizeLabel.setTooltip(null);
        }

        // Thumbnail and duration
        if (item.getThumbnail() != null) {
            try {
                Image croppedImage = ImageFx.cropCenterSquare(item.getThumbnail());
                thumbnailView.setImage(croppedImage);
            } catch (Exception e) {
                thumbnailView.setImage(null);
            }
        } else {
            thumbnailView.setImage(null);
        }

        openFolderButton.setDisable(false);

        // Show duration if available
        if (item.getDuration() != null && !item.getDuration().isEmpty()) {
            durationLabel.setText(item.getDuration());
            durationLabel.setVisible(true);
        } else {
            durationLabel.setVisible(false);
        }

        // Right block (button + format) remains as it was
        VBox buttonContainer = new VBox(0);
        buttonContainer.setAlignment(javafx.geometry.Pos.TOP_CENTER);
        buttonContainer.setMinHeight(62);
        buttonContainer.setPrefHeight(62);
        buttonContainer.setMaxHeight(62);
        Region topSpacer = new Region();
        topSpacer.setMinHeight(16);
        topSpacer.setPrefHeight(16);
        topSpacer.setMaxHeight(16);
        buttonContainer.getChildren().clear();
        buttonContainer.getChildren().addAll(topSpacer, openFolderButton, formatLabel);
        VBox.setMargin(formatLabel, new javafx.geometry.Insets(8, 0, 2, 0));

        VBox leftMeta = new VBox(6, titleBox, artistBox, albumBox);
        VBox rightMeta = new VBox(6, yearBox, genreBox, sizeBox);
        leftMeta.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        rightMeta.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        leftMeta.setPrefWidth(180);
        rightMeta.setPrefWidth(100);
        rightMeta.getStyleClass().add("meta-col-right");

        HBox metadataBox = new HBox(40, leftMeta, rightMeta);
        metadataBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        metadataBox.getStyleClass().add("metadata-box");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox.setMargin(thumbnailWrapper, new javafx.geometry.Insets(6, 0, 6, 10));
        HBox.setMargin(buttonContainer, new javafx.geometry.Insets(0, 16, 0, 0));

        hbox.getChildren().clear();
        hbox.getChildren().addAll(thumbnailWrapper, metadataBox, spacer, buttonContainer);

        setGraphic(hbox);
    }

    /**
     * Updates the progress layout for a conversion entry.
     * 
     * @param item - ConversionEntry item
     */
    private void showProgressLayout(ConversionEntry item) {
        double percent = item.getProgress();
        progressBar.setProgress(percent / 100.0);
        percentLabel.setText(String.format("%.0f%%", percent));
        progressBar.setPrefHeight(13);
        progressBar.setMinHeight(13);
        progressBar.setMaxHeight(13);
        
        HBox loadingBox = new HBox(loadingLabel);
        loadingBox.setAlignment(javafx.geometry.Pos.CENTER);
        loadingBox.setMinHeight(50);
        loadingBox.setPrefHeight(50);
        loadingBox.setMaxWidth(Double.MAX_VALUE);
        loadingBox.setPadding(javafx.geometry.Insets.EMPTY);
        
        StackPane progressStack = new StackPane(progressBar, percentLabel);
        VBox vbox = new VBox(loadingBox, progressStack);
        vbox.setSpacing(0);
        vbox.setFillWidth(true);
        vbox.setPadding(javafx.geometry.Insets.EMPTY);
        vbox.setMaxWidth(Double.MAX_VALUE);
        progressBar.prefWidthProperty().bind(vbox.widthProperty());
        
        setGraphic(vbox);
    }

    /**
     * Updates the labels of the context menu items based on the provided resource bundle.
     *
     * @param messages - The resource bundle containing the new labels.
     */
    public void updateContextMenuLabels(ResourceBundle messages) {
        ConversionEntry entry = getItem();
        initializeContextMenu();
        if (entry != null) {
            updateContextMenu(entry);
        }
    }

    /**
     * Formats the quality string for display in the cell.
     * 
     * @param q - Raw quality string.
     * @return Formatted quality string.
     */
    private String formatQualityForCell(String q) {
        if (q == null) return null;
        String trimmed = q.trim();
        if (trimmed.isEmpty()) return null;

        // Best (320 kbps) / Best (1080p+) / Best (Lossless)
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)^best\\s*\\(([^)]+)\\)\\s*$").matcher(trimmed);
        if (m.find()) {
            return m.group(1).trim();
        }

        // Remove only the "Best" prefix alone (e.g., "Best 192 kbps" -> "192 kbps")
        if (trimmed.toLowerCase().startsWith("best")) {
            String rest = trimmed.substring(4).trim();
            return rest.isEmpty() ? null : rest;
        }
        return trimmed;
    }

    /*
     * * Default constructor for cases where controllers/stage are not provided.
     */
    public ConversionCell() {
        this(null, null, null);
    }
}