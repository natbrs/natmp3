package com.example.view.orchestrators;

import com.example.controller.ConverterController;
import com.example.controller.models.ConversionEntry;
import com.example.view.cells.ConversionCell;
import com.example.view.components.FilterBar;
import com.example.view.components.FooterBar;
import com.example.view.handlers.ConversionHandler;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.geometry.Insets;
import java.util.function.BiConsumer;
import com.example.view.dialogs.QualityAdjustDialog;

/*
 * ViewComponent class to orchestrate view components.
 */
public class ViewComponent {
    private final ConverterController converterController;
    private final Stage primaryStage;
    private final String downloadDirectory;
    private final BiConsumer<Stage, Dialog<?>> centerDialogFunction;
    private final Runnable openPreferencesAction;
    
    private FilterBar filterBar;
    private FooterBar footerBar;
    private ConversionHandler conversionHandler;
    private ListView<ConversionEntry> historyListView;
    private CheckMenuItem showCountersItem;

    /**
     * Constructor for ViewComponent.
     * 
     * @param converterController - The controller managing conversions.
     * @param primaryStage - The primary stage of the application.
     * @param downloadDirectory - The initial download directory.
     * @param centerDialogFunction - Function to center dialogs.
     * @param openPreferencesAction - Action to open preferences dialog.
     */
    public ViewComponent(ConverterController converterController, Stage primaryStage,
        String downloadDirectory, BiConsumer<Stage, Dialog<?>> centerDialogFunction,
        Runnable openPreferencesAction) {
        this.converterController = converterController;
        this.primaryStage = primaryStage;
        this.downloadDirectory = downloadDirectory;
        this.centerDialogFunction = centerDialogFunction;
        this.openPreferencesAction = openPreferencesAction;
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
        
        if (converterController != null) {
            historyListView.getProperties().put("controller", converterController);

            // Create FilterBar
            FilteredList<ConversionEntry> filteredHistory = 
                new FilteredList<>(converterController.getConversionHistory(), entry -> true);
            filterBar = new FilterBar(filteredHistory, historyListView);
            historyListView.setItems(filteredHistory);

            // Injeta o confirmador de qualidade da VIEW no serviço
            converterController.getConversionService().setQualityConfirmProvider(
                (requested, adjusted) -> QualityAdjustDialog.confirm(primaryStage, requested, adjusted)
            );

            // Create FooterBar
            footerBar = new com.example.view.components.FooterBar(converterController, primaryStage, centerDialogFunction, openPreferencesAction);

            // Create ConversionHandler
            conversionHandler = new com.example.view.handlers.ConversionHandler(converterController, downloadDirectory, centerDialogFunction);
        }
        
        // Setup cell factory
        historyListView.setCellFactory(param -> {
            ConversionCell cell = new ConversionCell(converterController, primaryStage, centerDialogFunction);
            cell.setPadding(new Insets(6, 12, 6, 12));
            return cell;
        });
    }
    
    // Novo: ligar itens do menu View à UI
    public void bindViewMenuCheckItems(CheckMenuItem showFiltersItem, CheckMenuItem showCountersItem) {
        this.showCountersItem = showCountersItem;

        // Aplicar estado inicial e listeners de visibilidade dos botões de filtro
        if (filterBar != null && showFiltersItem != null) {
            boolean visible = showFiltersItem.isSelected();
            filterBar.getFilterBar().setManaged(visible);
            filterBar.getFilterBar().setVisible(visible);

            showFiltersItem.selectedProperty().addListener((obs, oldV, newV) -> {
                filterBar.getFilterBar().setManaged(newV);
                filterBar.getFilterBar().setVisible(newV);
            });
        }

        // Contadores: atualizar agora e ao mudar seleção/alterar histórico
        setupFilterCounterUpdates();
        if (this.showCountersItem != null) {
            this.showCountersItem.selectedProperty().addListener((obs, oldV, newV) -> {
                if (filterBar != null && converterController != null) {
                    filterBar.updateFilterCounts(converterController, this.showCountersItem);
                }
            });
        }
    }

    // Atualizar contadores usando o item do menu real (sem criar um novo)
    private void setupFilterCounterUpdates() {
        if (converterController == null || filterBar == null || showCountersItem == null) return;

        converterController.getConversionHistory().addListener(
            (javafx.collections.ListChangeListener<ConversionEntry>) c -> {
                filterBar.updateFilterCounts(converterController, showCountersItem);
            }
        );
        filterBar.updateFilterCounts(converterController, showCountersItem);
    }
    
    // Getters
    public FilterBar getFilterBar() { return filterBar; }
    public FooterBar getFooterBar() { return footerBar; }
    public ConversionHandler getConversionHandler() { return conversionHandler; }
    public ListView<ConversionEntry> getHistoryListView() { return historyListView; }
}