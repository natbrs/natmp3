package org.natmp3.view.cells;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.stage.Stage;

import org.kordamp.ikonli.javafx.FontIcon;
import org.natmp3.config.AppConfig;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.view.cells.actions.CellActions;
import org.natmp3.view.cells.bindings.CellI18nBinder;
import org.natmp3.view.cells.build.CellPartsFactory;
import org.natmp3.view.cells.error.CellErrorView;
import org.natmp3.view.cells.menu.CellContextMenu;
import org.natmp3.view.cells.metadata.CellMetadataCommitter;
import org.natmp3.view.cells.render.CellRenderer;
import org.natmp3.view.cells.support.LoadingDots;
import org.natmp3.view.dialogs.EditMetadataDialog;
import org.natmp3.view.utils.MetadataEditor;

import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.BiConsumer;

/*
 * Custom ListCell for displaying ConversionEntry items with metadata and progress. 
 */
public class ConversionCell extends ListCell<ConversionEntry> {

    private final CellPartsFactory.Parts ui;
    private final ConverterController converterController;
    private final CellRenderer renderer;
    private final CellMetadataCommitter metadataCommitter;
    private final CellMetadataCommitter.ViewParts metadataViewParts;
    private final Stage primaryStage;
    private final LoadingDots loadingDots;

    private final CellErrorView errorView = new CellErrorView();

    private final CellContextMenu contextMenuFactory;
    private ContextMenu contextMenu;

    private Button openFolderButton = new Button();
    {
        FontIcon folderIcon = new FontIcon("far-folder-open");
        folderIcon.getStyleClass().add("folder-icon");
        folderIcon.setIconSize(24);
        openFolderButton.setGraphic(folderIcon);
        openFolderButton.getStyleClass().add("folder-btn");
        openFolderButton.setTooltip(new Tooltip(LanguageConfig.getInstance().getString("tooltip.open_folder")));
    }

    private final CellActions actions;

    /**
     * Constructs a ConversionCell with necessary controllers and stage references.
     *
     * @param converterController - Controller for conversion operations.
     * @param primaryStage        - Primary application stage.
     */
    public ConversionCell(ConverterController converterController, Stage primaryStage,
            BiConsumer<Stage, Dialog<?>> centerDialogFunction) {

        super();
        this.converterController = converterController;
        this.primaryStage = primaryStage;

        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        // Initialize UI components and related classes
        this.ui = CellPartsFactory.create(messages);
        this.renderer = new CellRenderer(ui.toRendererParts());
        listViewProperty().addListener((obs, oldList, list) -> {
            if (list == null)
                return;
            list.widthProperty().addListener((o, prev, width) -> {
                if (isEmpty() || getItem() == null)
                    return;
                requestLayout();
                if (getGraphic() instanceof Parent parent) {
                    parent.requestLayout();
                }
            });
        });
        this.metadataCommitter = new CellMetadataCommitter(converterController);
        this.metadataViewParts = new CellMetadataCommitter.ViewParts(
                ui.titleValue,
                ui.artistValue,
                ui.albumValue,
                ui.yearValue,
                ui.genreValue);
        this.loadingDots = new LoadingDots(ui.loadingLabel);
        this.actions = new CellActions(
                converterController,
                () -> getScene() != null ? (Stage) getScene().getWindow() : primaryStage,
                centerDialogFunction);

        this.contextMenuFactory = new CellContextMenu(
                entry -> {
                    if (this.converterController != null)
                        this.converterController.cancelConversion(entry);
                },
                this::handlePlayFile,
                this::handleOpenFolder,
                this::handleCopyUrl,
                entry -> {
                    if (entry == null)
                        return;
                    if (!actions.checkFilePresence(entry,
                            () -> actions.removeFromHistory(entry),
                            () -> handleRetryConversion(entry)))
                        return;
                    if (!actions.canEditMetadata(entry))
                        return;
                    EditMetadataDialog.show(primaryStage, entry, this.converterController,
                            () -> actions.removeFromHistory(entry),
                            () -> handleRetryConversion(entry));
                    ListView<ConversionEntry> lv = getListView();
                    if (lv != null)
                        Platform.runLater(lv::refresh);
                },
                this::handleRetryConversion,
                this::handleRemoveFromHistory,
                entries -> {
                    if (this.converterController == null || entries == null || entries.isEmpty())
                        return;
                    this.converterController.removeFromHistory(new ArrayList<>(entries));
                },
                this::handleDeleteFiles);

        ui.openFolderButton.setOnAction(event -> {
            ConversionEntry item = getItem();
            if (item != null && item.isCompleted()) {
                handleOpenFolder(item);
            }
        });

        this.setOnContextMenuRequested(event -> {
            if (!this.isEmpty()) {
                ConversionEntry entry = this.getItem();
                updateContextMenu(entry);
                if (contextMenu != null && !contextMenu.getItems().isEmpty()) {
                    contextMenu.show(this, event.getScreenX(), event.getScreenY());
                }
                event.consume();
            }
        });

        MetadataEditor.makeEditable(ui.titleValue,
                () -> {
                    ConversionEntry e = getItem();
                    return e != null ? e.getTitle() : null;
                },
                newVal -> metadataCommitter.commit(getItem(), "title", newVal, metadataViewParts, getListView()));
        MetadataEditor.makeEditable(ui.artistValue,
                () -> {
                    ConversionEntry e = getItem();
                    return e != null ? e.getArtist() : null;
                },
                newVal -> metadataCommitter.commit(getItem(), "artist", newVal, metadataViewParts, getListView()));
        MetadataEditor.makeEditable(ui.albumValue,
                () -> {
                    ConversionEntry e = getItem();
                    return e != null ? e.getAlbum() : null;
                },
                newVal -> metadataCommitter.commit(getItem(), "album", newVal, metadataViewParts, getListView()));
        MetadataEditor.makeEditableNumeric(ui.yearValue,
                () -> {
                    ConversionEntry e = getItem();
                    return e != null ? e.getYear() : null;
                },
                newVal -> metadataCommitter.commit(getItem(), "year", newVal, metadataViewParts, getListView()));
        MetadataEditor.makeEditable(ui.genreValue,
                () -> {
                    ConversionEntry e = getItem();
                    return e != null ? e.getGenre() : null;
                },
                newVal -> metadataCommitter.commit(getItem(), "genre", newVal, metadataViewParts, getListView()));

        CellI18nBinder.bind(
                this,
                this::applyI18n,
                () -> {
                    ConversionEntry it = getItem();
                    if (it != null)
                        updateItem(it, false);
                });

        initializeContextMenu();
    }

    /**
     * Updates the cell item with metadata and handles error display.
     * 
     * @param item  - ConversionEntry item
     * @param empty - Whether the cell is empty
     */
    @Override
    protected void updateItem(ConversionEntry item, boolean empty) {
        ConversionEntry previous = getItem();
        super.updateItem(item, empty);
        setPadding(Insets.EMPTY);
        if (item == previous && isEditingInside()) {
            return;
        }
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        if (empty || item == null) {
            errorView.clear();
            setGraphic(null);
            return;
        }
        if (item.isCompleted()) {
            if (CellErrorView.isErrorTitle(item)) {
                errorView.setError(
                        item,
                        () -> getScene() != null ? (Stage) getScene().getWindow() : primaryStage,
                        () -> handleRetryConversion(item),
                        () -> {
                            ListView<ConversionEntry> lv = getListView();
                            if (lv != null)
                                Platform.runLater(lv::refresh);
                            if (converterController != null) {
                                Platform.runLater(() -> converterController.saveConversionHistory());
                            }
                        },
                        messages);
                errorView.updateForCell(this);
                setGraphic(errorView.getNode());
                return;
            }
            errorView.clear();
            showNormalLayout(item);
            return;
        }
        errorView.clear();
        loadingDots.setBaseText(resolveStageBaseText(item, messages));
        showProgressLayout(item);
        loadingDots.start();
    }

    /**
     * Resolves the base text for the loading stage of the conversion entry.
     *
     * @param item     - Conversion entry
     * @param messages - Resource bundle for localized messages
     * @return The resolved base text for the loading stage.
     */
    private String resolveStageBaseText(ConversionEntry item, ResourceBundle messages) {
        String fallback = (messages != null && messages.containsKey("status.loading"))
                ? messages.getString("status.loading")
                : "Loading...";
        if (messages == null || item == null) {
            return fallback;
        }
        String key = item.getStageKey();
        if (key != null && !key.isBlank() && messages.containsKey(key)) {
            String val = messages.getString(key);
            if (val != null && !val.isBlank()) {
                return val;
            }
        }
        return fallback;
    }

    /**
     * Checks if the cell is currently being edited inside a text input control.
     * 
     * @return true if editing inside, false otherwise
     */
    private boolean isEditingInside() {
        Node focus = getScene() != null ? getScene().getFocusOwner() : null;
        if (!(focus instanceof TextInputControl))
            return false;
        Node node = focus;
        while (node != null) {
            if (node == this)
                return true;
            node = node.getParent();
        }
        return false;
    }

    /**
     * Handles retrying a conversion for the given entry.
     * 
     * @param entry - Conversion entry to retry.
     */
    private void handleRetryConversion(ConversionEntry entry) {
        if (entry == null)
            return;
        if (!actions.canRetryConversion(entry))
            return;

        String loading = LanguageConfig.getInstance().getString("status.loading");
        String dir = actions.resolveRetryDirectory(entry, AppConfig.DEFAULT_DOWNLOAD_DIR);
        actions.prepareEntryForRetry(entry, loading);

        // View responsibilities (do not move to Actions)
        showProgressLayout(entry);
        ListView<ConversionEntry> lv = getListView();
        if (lv != null)
            lv.refresh();

        actions.retryConversion(entry, dir);
    }

    /**
     * Updates context menu for the given conversion entry.
     *
     * @param entry - Conversion entry to update menu for.
     */
    private void updateContextMenu(ConversionEntry entry) {
        if (entry == null)
            return;
        initializeContextMenu();

        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        contextMenuFactory.populate(contextMenu, entry, getListView(), messages);
    }

    /**
     * Applies internationalization to the cell's text elements.
     * 
     * @param messages - The resource bundle containing the localized strings.
     */
    private void applyI18n(ResourceBundle messages) {
        if (messages == null)
            return;
        loadingDots.setBaseText(resolveStageBaseText(getItem(), messages));
        ui.openFolderButton.setTooltip(new Tooltip(messages.getString("tooltip.open_folder")));
        updateContextMenuLabels(messages);
    }

    /*
     * Initializes the context menu for the cell.
     */
    private void initializeContextMenu() {
        if (contextMenu == null) {
            contextMenu = contextMenuFactory.create();
            setContextMenu(contextMenu);
        }
    }

    /**
     * Handles playing the audio file for the given entry.
     *
     * @param entry - Conversion entry to play file for.
     */
    private void handlePlayFile(ConversionEntry entry) {
        if (entry == null)
            return;
        if (!actions.checkFilePresence(entry,
                () -> actions.removeFromHistory(entry),
                () -> handleRetryConversion(entry)))
            return;
        actions.playFile(entry);
    }

    /**
     * Handles opening the folder containing the audio file for the given entry.
     *
     * @param entry - Conversion entry to open folder for.
     */
    private void handleOpenFolder(ConversionEntry entry) {
        if (entry == null)
            return;
        if (!actions.checkFilePresence(entry,
                () -> actions.removeFromHistory(entry),
                () -> handleRetryConversion(entry)))
            return;
        actions.openFolder(entry);
    }

    /**
     * Handles copying the URL of the given entry to the clipboard.
     * 
     * @param entry - Conversion entry to copy URL for.
     */
    private void handleCopyUrl(ConversionEntry entry) {
        actions.copyUrl(entry);
    }

    /**
     * Handles removing the given entry from the conversion history.
     * 
     * @param entry - Conversion entry to remove from history.
     */
    private void handleRemoveFromHistory(ConversionEntry entry) {
        actions.removeFromHistory(entry);
    }

    /**
     * Handles deleting the files for the given list of conversion entries.
     *
     * @param selectedItems - List of conversion entries to delete files for.
     * @param count         - Number of files to delete.
     */
    private void handleDeleteFiles(List<ConversionEntry> selectedItems, int count) {
        actions.deleteFiles(selectedItems, count);
    }

    /**
     * Displays the normal layout for successful conversions.
     *
     * @param item - ConversionEntry item
     */
    private void showNormalLayout(ConversionEntry item) {
        renderer.renderNormal(this, item);
    }

    /**
     * Updates the progress layout for a conversion entry.
     * 
     * @param item - ConversionEntry item
     */
    private void showProgressLayout(ConversionEntry item) {
        renderer.renderProgress(this, item);
    }

    /**
     * Updates the labels of the context menu items based on the provided resource
     * bundle.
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

    /*
     * * Default constructor for cases where controllers/stage are not provided.
     */
    public ConversionCell() {
        this(null, null, null);
    }
}