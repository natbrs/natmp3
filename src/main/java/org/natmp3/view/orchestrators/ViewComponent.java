package org.natmp3.view.orchestrators;

import javafx.beans.binding.Bindings;
import javafx.collections.ListChangeListener;
import javafx.collections.transformation.FilteredList;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.geometry.Insets;
import java.util.function.BiConsumer;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.view.cells.ConversionCell;
import org.natmp3.view.components.FilterBar;
import org.natmp3.view.components.FooterBar;
import org.natmp3.view.dialogs.QualityAdjustDialog;
import org.natmp3.view.handlers.ConversionHandler;

/*
 * ViewComponent class to orchestrate view components.
 */
public class ViewComponent {
    private final ConverterController converterController;
    private final Stage primaryStage;
    private final String downloadDirectory;
    private final BiConsumer<Stage, Dialog<?>> centerDialogFunction;
    private final Runnable openPreferencesAction;
    private final Runnable openAboutAction;

    private FilterBar filterBar;
    private FooterBar footerBar;
    private ConversionHandler conversionHandler;
    private ListView<ConversionEntry> historyListView;
    private CheckMenuItem showCountersItem;

    /**
     * Constructor for ViewComponent.
     * 
     * @param converterController   - The controller managing conversions.
     * @param primaryStage          - The primary stage of the application.
     * @param downloadDirectory     - The initial download directory.
     * @param centerDialogFunction  - Function to center dialogs.
     * @param openPreferencesAction - Action to open preferences dialog.
     */
    public ViewComponent(ConverterController converterController, Stage primaryStage,
            String downloadDirectory, BiConsumer<Stage, Dialog<?>> centerDialogFunction,
            Runnable openPreferencesAction, Runnable openAboutAction) {
        this.converterController = converterController;
        this.primaryStage = primaryStage;
        this.downloadDirectory = downloadDirectory;
        this.centerDialogFunction = centerDialogFunction;
        this.openPreferencesAction = openPreferencesAction;
        this.openAboutAction = openAboutAction;
    }

    /**
     * Initializes the view components.
     * 
     * @param handlePasteUrlAction - Action to handle pasting URL from clipboard.
     */
    public void initializeComponents(Runnable handlePasteUrlAction) {
        // Create ListView
        historyListView = new ListView<>();
        historyListView.getStyleClass().add("history-list-view");
        historyListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);

        historyListView.setOnMouseClicked(event -> {
            Node node = event.getTarget() instanceof Node ? (Node) event.getTarget() : null;
            boolean clickedOnCell = false;
            while (node != null && node != historyListView) {
                if (node instanceof ListCell && !(((ListCell<?>) node).isEmpty())) {
                    clickedOnCell = true;
                    break;
                }
                node = node.getParent();
            }
            if (!clickedOnCell) {
                historyListView.getSelectionModel().clearSelection();
            }
        });

        if (converterController != null) {
            historyListView.getProperties().put("controller", converterController);
            FilteredList<ConversionEntry> filteredHistory = new FilteredList<>(
                    converterController.getConversionHistory(), entry -> true);
            filterBar = new FilterBar(filteredHistory, historyListView);
            historyListView.setItems(filteredHistory);

            LanguageConfig language = LanguageConfig.getInstance();
            Label emptyHistoryLabel = new Label();
            emptyHistoryLabel.textProperty().bind(Bindings.createStringBinding(
                    () -> language.getString("history.empty"), language.resourcesProperty()));
            emptyHistoryLabel.visibleProperty().bind(Bindings.isEmpty(converterController.getConversionHistory()));
            historyListView.setPlaceholder(emptyHistoryLabel);

            converterController.getConversionService().setQualityConfirmProvider(
                    (requested, adjusted) -> QualityAdjustDialog.confirm(primaryStage, requested, adjusted));

            // Create FooterBar
            this.footerBar = new FooterBar(converterController, primaryStage, centerDialogFunction,
                    openPreferencesAction, openAboutAction);

            // Create ConversionHandler
            conversionHandler = new ConversionHandler(converterController, downloadDirectory, centerDialogFunction);
        }

        // Setup cell factory
        historyListView.setCellFactory(param -> {
            ConversionCell cell = new ConversionCell(converterController, primaryStage, centerDialogFunction);
            cell.setPadding(new Insets(6, 12, 6, 12));
            return cell;
        });
    }

    /**
     * Binds menu check items to view components.
     * 
     * @param showFiltersItem  - CheckMenuItem to show/hide filters
     * @param showCountersItem - CheckMenuItem to show/hide counters
     */
    public void bindViewMenuCheckItems(CheckMenuItem showFiltersItem, CheckMenuItem showCountersItem) {
        this.showCountersItem = showCountersItem;

        // Apply initial state and visibility listeners for filter buttons
        if (filterBar != null && showFiltersItem != null) {
            boolean visible = showFiltersItem.isSelected();
            filterBar.getFilterBar().setManaged(visible);
            filterBar.getFilterBar().setVisible(visible);

            showFiltersItem.selectedProperty().addListener((obs, oldV, newV) -> {
                filterBar.getFilterBar().setManaged(newV);
                filterBar.getFilterBar().setVisible(newV);
            });
        }

        // Update now and when selection/history changes
        setupFilterCounterUpdates();
        if (this.showCountersItem != null) {
            this.showCountersItem.selectedProperty().addListener((obs, oldV, newV) -> {
                if (filterBar != null && converterController != null) {
                    filterBar.updateFilterCounts(converterController, this.showCountersItem);
                }
            });
        }
    }

    /*
     * Sets up updates for filter counters.
     */
    private void setupFilterCounterUpdates() {
        if (converterController == null || filterBar == null || showCountersItem == null)
            return;

        converterController.getConversionHistory().addListener(
                (ListChangeListener<ConversionEntry>) c -> {
                    filterBar.updateFilterCounts(converterController, showCountersItem);
                });
        filterBar.updateFilterCounts(converterController, showCountersItem);
    }

    // Getters
    public FilterBar getFilterBar() { return filterBar; }
    public FooterBar getFooterBar() { return footerBar; }
    public ConversionHandler getConversionHandler() { return conversionHandler; }
    public ListView<ConversionEntry> getHistoryListView() { return historyListView; }
}