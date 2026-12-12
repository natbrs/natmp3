package org.natmp3.view.build;

import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.stage.Stage;
import java.io.File;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.view.utils.DialogUtils;
import org.natmp3.view.utils.OsActions;

import java.util.ResourceBundle;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import java.util.function.Supplier;

/*
 * MenuBarBuilder class to build the application's menu bar.
 */
public class MenuBarBuilder {
    private final Stage primaryStage;
    private final Supplier<String> downloadDirectory;
    private final Consumer<String> pasteUrlAction;
    private final Runnable openPreferencesAction;
    private final BiConsumer<Stage, Dialog<?>> centerDialogFunction;
    private final PreferencesService preferencesService;
    private Menu fileMenu;
    private Menu editMenu;
    private Menu viewMenu;
    private Menu helpMenu;
    private CheckMenuItem showFiltersItem;
    private CheckMenuItem showCountersItem;
    private MenuItem aboutItem;

    /**
     * Constructor for MenuBarBuilder.
     * 
     * @param primaryStage          - The primary stage of the application.
     * @param downloadDirectory     - The current download directory.
     * @param pasteUrlAction        - Action to paste URL from clipboard.
     * @param openPreferencesAction - Action to open preferences dialog.
     * @param centerDialogFunction  - Function to center dialogs.
     */
    public MenuBarBuilder(Stage primaryStage, Supplier<String> downloadDirectory,
            Consumer<String> pasteUrlAction, Runnable openPreferencesAction,
            BiConsumer<Stage, Dialog<?>> centerDialogFunction,
            PreferencesService preferencesService) {
        this.primaryStage = primaryStage;
        this.downloadDirectory = downloadDirectory;
        this.pasteUrlAction = pasteUrlAction;
        this.openPreferencesAction = openPreferencesAction;
        this.centerDialogFunction = centerDialogFunction;
        this.preferencesService = preferencesService;
    }

    /**
     * Builds and returns the MenuBar.
     * 
     * @return MenuBar - The constructed MenuBar.
     */
    public MenuBar build() {
        MenuBar menuBar = new MenuBar();

        menuBar.setUseSystemMenuBar(true);

        // File Menu
        fileMenu = createFileMenu();

        // Edit Menu
        editMenu = createEditMenu();

        // View Menu
        viewMenu = createViewMenu();

        // Help Menu
        helpMenu = createHelpMenu();

        menuBar.getMenus().addAll(fileMenu, editMenu, viewMenu, helpMenu);
        return menuBar;
    }

    /**
     * Creates the File menu.
     * 
     * @return Menu - The File menu.
     */
    private Menu createFileMenu() {
        Menu fileMenu = new Menu("File");

        MenuItem pasteUrlMenuItem = new MenuItem("Paste URL");
        pasteUrlMenuItem.setOnAction(e -> {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            if (clipboard.hasString()) {
                String url = clipboard.getString();
                pasteUrlAction.accept(url);
            }
        });
        pasteUrlMenuItem.setAccelerator(new KeyCodeCombination(KeyCode.V, KeyCombination.SHORTCUT_DOWN));

        MenuItem openDownloadFolder = new MenuItem("Open download folder");
        openDownloadFolder.setOnAction(e -> openDownloadFolderAction());
        // Ctrl/Cmd + J
        openDownloadFolder.setAccelerator(new KeyCodeCombination(KeyCode.J, KeyCombination.SHORTCUT_DOWN));

        MenuItem exitItem = new MenuItem("Exit");
        exitItem.setOnAction(e -> Platform.exit());

        fileMenu.getItems().addAll(pasteUrlMenuItem, openDownloadFolder,
                new SeparatorMenuItem(), exitItem);
        return fileMenu;
    }

    /**
     * Creates the Edit menu.
     * 
     * @return Menu - The Edit menu.
     */
    private Menu createEditMenu() {
        Menu editMenu = new Menu("Edit");
        MenuItem pref = new MenuItem("Preferences");
        pref.setOnAction(event -> openPreferencesAction.run());
        editMenu.getItems().add(pref);
        return editMenu;
    }

    /**
     * Creates the View menu.
     * 
     * @return Menu - The View menu.
     */
    private Menu createViewMenu() {
        Menu viewMenu = new Menu("View");
        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        if (showFiltersItem == null) {
            showFiltersItem = new CheckMenuItem(
                    messages.containsKey("menu.show.filters") ? messages.getString("menu.show.filters")
                            : "Show Filter Buttons");
            showFiltersItem.setSelected(preferencesService.isShowFilters());
            showFiltersItem.setOnAction(e -> preferencesService.setShowFilters(showFiltersItem.isSelected()));
        }

        if (showCountersItem == null) {
            showCountersItem = new CheckMenuItem(
                    messages.containsKey("menu.show.counters") ? messages.getString("menu.show.counters")
                            : "Show Counters");
            showCountersItem.setSelected(preferencesService.isShowCounters());
            showCountersItem.setOnAction(e -> preferencesService.setShowCounters(showCountersItem.isSelected()));
        }

        viewMenu.getItems().addAll(showFiltersItem, showCountersItem);
        return viewMenu;
    }

    /**
     * Creates the Help menu.
     * 
     * @return Menu - The Help menu.
     */
    private Menu createHelpMenu() {
        Menu helpMenu = new Menu("Help");
        aboutItem = new MenuItem("About");
        aboutItem.setOnAction(e -> showAboutDialog());
        helpMenu.getItems().add(aboutItem);
        return helpMenu;
    }

    /*
     * Opens the download folder in the system file explorer.
     */
    private void openDownloadFolderAction() {
        File folder = new File(downloadDirectory.get());
        if (folder.exists()) {
            try {
                OsActions.openFile(folder);
            } catch (Exception ignored) {
            }
        }
    }

    /*
     * Shows the About dialog.
     */
    private void showAboutDialog() {
        Alert about = new Alert(Alert.AlertType.INFORMATION);
        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        about.setTitle(messages.getString("dialog.about.title"));
        about.setHeaderText(messages.getString("dialog.about.header"));
        about.setContentText(DialogUtils.aboutContent(messages));

        about.initOwner(primaryStage);
        if (centerDialogFunction != null) {
            centerDialogFunction.accept(primaryStage, about);
        }
        about.showAndWait();
    }

    /**
     * Updates the menu labels based on the provided resource bundle.
     * 
     * @param messages - The resource bundle containing the new labels.
     */
    public void updateMenuLabels(ResourceBundle messages) {
        // Update menu headers
        fileMenu.setText(messages.getString("menu.file"));
        editMenu.setText(messages.getString("menu.edit"));
        viewMenu.setText(messages.getString("menu.view"));
        helpMenu.setText(messages.getString("menu.help"));

        // Recreate File menu items with updated labels and reattach actions
        fileMenu.getItems().clear();
        MenuItem pasteUrlMenuItem = new MenuItem(messages.getString("menu.context.paste_url"));
        pasteUrlMenuItem.setOnAction(e -> {
            if (pasteUrlAction != null) {
                Clipboard clipboard = Clipboard.getSystemClipboard();
                if (clipboard.hasString()) {
                    pasteUrlAction.accept(clipboard.getString());
                }
            }
        });
        pasteUrlMenuItem.setAccelerator(new KeyCodeCombination(KeyCode.V, KeyCombination.SHORTCUT_DOWN));

        MenuItem openDownloadFolder = new MenuItem(messages.getString("menu.context.open_folder"));
        openDownloadFolder.setOnAction(e -> openDownloadFolderAction());
        openDownloadFolder.setAccelerator(new KeyCodeCombination(KeyCode.J, KeyCombination.SHORTCUT_DOWN));

        MenuItem exitItem = new MenuItem(messages.getString("menu.context.exit"));
        exitItem.setOnAction(e -> Platform.exit());
        fileMenu.getItems().addAll(pasteUrlMenuItem, openDownloadFolder, new SeparatorMenuItem(), exitItem);

        // Recreate Edit menu
        editMenu.getItems().clear();
        MenuItem preferencesItem = new MenuItem(messages.getString("menu.context.preferences"));
        preferencesItem.setOnAction(event -> {
            if (openPreferencesAction != null) {
                openPreferencesAction.run();
            }
        });
        editMenu.getItems().add(preferencesItem);

        // Update View menu item texts and reattach them while preserving state
        viewMenu.getItems().clear();

        if (showFiltersItem == null) {
            showFiltersItem = new CheckMenuItem(messages.getString("menu.show.filters"));
            showFiltersItem.setSelected(preferencesService.isShowFilters());
            showFiltersItem.setOnAction(e -> preferencesService.setShowFilters(showFiltersItem.isSelected()));
        } else {
            showFiltersItem.setText(messages.getString("menu.show.filters"));
        }

        if (showCountersItem == null) {
            showCountersItem = new CheckMenuItem(messages.getString("menu.show.counters"));
            showCountersItem.setSelected(preferencesService.isShowCounters());
            showCountersItem.setOnAction(e -> preferencesService.setShowCounters(showCountersItem.isSelected()));
        } else {
            showCountersItem.setText(messages.getString("menu.show.counters"));
        }

        viewMenu.getItems().addAll(showFiltersItem, showCountersItem);

        if (aboutItem != null) {
            aboutItem.setText(messages.getString("menu.context.about"));
        }
    }

    /**
     * Returns the menu item for toggling filter visibility.
     * 
     * @return the menu item for toggling filter visibility.
     */
    public CheckMenuItem getShowFiltersItem() {
        return showFiltersItem;
    }

    /**
     * Returns the menu item for toggling counter visibility.
     * 
     * @return the menu item for toggling counter visibility.
     */
    public CheckMenuItem getShowCountersItem() {
        return showCountersItem;
    }
}