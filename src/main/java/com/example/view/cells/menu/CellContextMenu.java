package com.example.view.cells.menu;

import com.example.controller.models.ConversionEntry;
import com.example.view.cells.error.CellErrorView;

import javafx.scene.control.ContextMenu;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;

import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/*
 * CellContextMenu class to create and populate context menus for conversion entries.
 */
public final class CellContextMenu {

    private final Consumer<ConversionEntry> onCancel;
    private final Consumer<ConversionEntry> onPlay;
    private final Consumer<ConversionEntry> onOpenFolder;
    private final Consumer<ConversionEntry> onCopyUrl;
    private final Consumer<ConversionEntry> onEditMetadata;
    private final Consumer<ConversionEntry> onRetry;
    private final Consumer<ConversionEntry> onRemoveFromHistory;

    private final Consumer<List<ConversionEntry>> onRemoveSelectedFromHistory;
    private final BiConsumer<List<ConversionEntry>, Integer> onDeleteFiles;

    /**
     * Constructs a CellContextMenu with the provided action handlers for various menu options.
     * 
     * @param onCancel - Action handler for the "Cancel" menu item
     * @param onPlay - Action handler for the "Play" menu item
     * @param onOpenFolder - Action handler for the "Open Folder" menu item
     * @param onCopyUrl - Action handler for the "Copy URL" menu item
     * @param onEditMetadata - Action handler for the "Edit Metadata" menu item
     * @param onRetry - Action handler for the "Retry" menu item
     * @param onRemoveFromHistory - Action handler for the "Remove from History" menu item
     * @param onRemoveSelectedFromHistory - Action handler for the "Remove Selected from History" menu item (multi-select)
     * @param onDeleteFiles - Action handler for the "Delete Files" menu item (multi-select, with count)
     */
    public CellContextMenu(
        Consumer<ConversionEntry> onCancel,
        Consumer<ConversionEntry> onPlay,
        Consumer<ConversionEntry> onOpenFolder,
        Consumer<ConversionEntry> onCopyUrl,
        Consumer<ConversionEntry> onEditMetadata,
        Consumer<ConversionEntry> onRetry,
        Consumer<ConversionEntry> onRemoveFromHistory,
        Consumer<List<ConversionEntry>> onRemoveSelectedFromHistory,
        BiConsumer<List<ConversionEntry>, Integer> onDeleteFiles
    ) {
        this.onCancel = onCancel;
        this.onPlay = onPlay;
        this.onOpenFolder = onOpenFolder;
        this.onCopyUrl = onCopyUrl;
        this.onEditMetadata = onEditMetadata;
        this.onRetry = onRetry;
        this.onRemoveFromHistory = onRemoveFromHistory;
        this.onRemoveSelectedFromHistory = onRemoveSelectedFromHistory;
        this.onDeleteFiles = onDeleteFiles;
    }

    /**
     * Creates a new ContextMenu instance.
     * 
     * @return a new ContextMenu instance
     */
    public ContextMenu create() {
        return new ContextMenu();
    }

    /**
     * Populates the ContextMenu based on the ConversionEntry state and ListView selection.
     * 
     * @param menu - The ContextMenu to populate
     * @param entry - The ConversionEntry associated with the context menu
     * @param listView - The ListView containing the entry (used for multi-selection)
     * @param messages - ResourceBundle for localized strings
     */
    public void populate(ContextMenu menu, ConversionEntry entry, ListView<ConversionEntry> listView, ResourceBundle messages) {
        if (menu == null || entry == null) return;

        menu.getItems().clear();

        // In progress -> only Cancel
        if (!entry.isCompleted()) {
            MenuItem cancelItem = new MenuItem(messages.getString("context.cancel"));
            cancelItem.setOnAction(e -> {
                if (onCancel != null) onCancel.accept(entry);
            });
            menu.getItems().add(cancelItem);
            return;
        }

        boolean isError = CellErrorView.isFailedEntry(entry);

        List<ConversionEntry> selected = snapshotSelection(listView, entry);
        int count = selected.size();

        // Error entries -> limited options
        if (isError) {
            if (count > 1) {
                boolean allErrors = true;
                for (ConversionEntry ce : selected) {
                    if (!CellErrorView.isFailedEntry(ce)) {
                        allErrors = false;
                        break;
                    }
                }

                if (allErrors) {
                    MenuItem retrySelected = new MenuItem(msg(messages, "context.retry_selected", "Retry selected"));
                    retrySelected.setOnAction(e -> {
                        if (onRetry == null) return;
                        for (ConversionEntry ce : selected) onRetry.accept(ce);
                    });
                    menu.getItems().add(retrySelected);
                }

                MenuItem removeSelected = new MenuItem(messages.getString("context.remove_selected"));
                removeSelected.setOnAction(e -> {
                    if (onRemoveSelectedFromHistory != null) onRemoveSelectedFromHistory.accept(selected);
                });
                menu.getItems().add(removeSelected);

                MenuItem deleteFilesItem = new MenuItem(messages.getString("context.delete_multiple"));
                deleteFilesItem.setOnAction(e -> {
                    if (onDeleteFiles != null) onDeleteFiles.accept(selected, count);
                });
                menu.getItems().add(deleteFilesItem);

                return;
            }

            MenuItem retryItem = new MenuItem(messages.getString("context.retry"));
            retryItem.setOnAction(e -> { if (onRetry != null) onRetry.accept(entry); });

            MenuItem removeHistoryItem = new MenuItem(messages.getString("context.remove_history"));
            removeHistoryItem.setOnAction(e -> { if (onRemoveFromHistory != null) onRemoveFromHistory.accept(entry); });

            menu.getItems().addAll(retryItem, removeHistoryItem);
            return;
        }

        // Success entries
        if (count == 1) {
            MenuItem playItem = new MenuItem(messages.getString("context.play"));
            playItem.setOnAction(e -> { if (onPlay != null) onPlay.accept(entry); });

            MenuItem openFolderItem = new MenuItem(messages.getString("context.open_folder"));
            openFolderItem.setOnAction(e -> { if (onOpenFolder != null) onOpenFolder.accept(entry); });

            MenuItem copyUrlItem = new MenuItem(msg(messages, "context.copy_url", "Copy URL"));
            copyUrlItem.setOnAction(e -> { if (onCopyUrl != null) onCopyUrl.accept(entry); });

            MenuItem editMetadataItem = new MenuItem(messages.getString("context.edit_metadata"));
            editMetadataItem.setOnAction(e -> { if (onEditMetadata != null) onEditMetadata.accept(entry); });

            MenuItem retryItem = new MenuItem(messages.getString("context.retry"));
            retryItem.setOnAction(e -> { if (onRetry != null) onRetry.accept(entry); });

            MenuItem removeHistoryItem = new MenuItem(messages.getString("context.remove_history"));
            removeHistoryItem.setOnAction(e -> { if (onRemoveFromHistory != null) onRemoveFromHistory.accept(entry); });

            MenuItem deleteFileItem = new MenuItem(messages.getString("context.delete"));
            deleteFileItem.setOnAction(e -> { if (onDeleteFiles != null) onDeleteFiles.accept(selected, 1); });

            menu.getItems().addAll(
                playItem,
                openFolderItem,
                copyUrlItem,
                editMetadataItem,
                retryItem,
                removeHistoryItem,
                deleteFileItem
            );
            return;
        }

        // Multi-select (success/mixed)
        MenuItem retrySelected = new MenuItem(msg(messages, "context.retry_selected", "Retry selected"));
        retrySelected.setOnAction(e -> {
            if (onRetry == null) return;
            for (ConversionEntry ce : selected) onRetry.accept(ce);
        });

        // Remove selected from history (multi-select)
        MenuItem removeSelected = new MenuItem(messages.getString("context.remove_selected"));
        removeSelected.setOnAction(e -> {
            if (onRemoveSelectedFromHistory != null) onRemoveSelectedFromHistory.accept(selected);
        });

        // Delete files for selected (multi-select)
        MenuItem deleteFilesItem = new MenuItem(messages.getString("context.delete_multiple"));
        deleteFilesItem.setOnAction(e -> {
            if (onDeleteFiles != null) onDeleteFiles.accept(selected, count);
        });

        menu.getItems().addAll(retrySelected, removeSelected, deleteFilesItem);
    }
    
    /**
     * Creates a snapshot of the currently selected ConversionEntry items.
     * 
     * @param listView - The ListView containing the items
     * @param fallbackSingle - A single entry to include if selection is empty
     * @return a List of selected entries, or a list with fallbackSingle if empty
     */
    private static List<ConversionEntry> snapshotSelection(ListView<ConversionEntry> listView, ConversionEntry fallbackSingle) {
        if (listView != null && listView.getSelectionModel() != null) {
            var sel = listView.getSelectionModel().getSelectedItems();
            if (sel != null && !sel.isEmpty()) return new ArrayList<>(sel);
        }
        List<ConversionEntry> out = new ArrayList<>(1);
        if (fallbackSingle != null) out.add(fallbackSingle);
        return out;
    }

    /**
     * Helper method to get a localized message with a fallback.
     * 
     * @param messages - The ResourceBundle containing localized strings
     * @param key - The key for the desired message
     * @param fallback - The fallback string to use if the key is not found
     * @return the localized message if found, otherwise the fallback string
     */
    private static String msg(ResourceBundle messages, String key, String fallback) {
        if (messages != null && messages.containsKey(key)) return messages.getString(key);
        return fallback;
    }
}
