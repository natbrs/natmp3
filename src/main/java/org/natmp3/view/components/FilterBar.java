package org.natmp3.view.components;

import javafx.collections.ListChangeListener;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.control.ListView;
import java.util.ResourceBundle;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;

/*
 * FilterBar class to provide filtering options for conversion entries.
 */
public class FilterBar {
    private final HBox filterBar;
    private final ToggleButton allBtn;
    private final ToggleButton completeBtn;
    private final ToggleButton processingBtn;
    private final ToggleButton failedBtn;
    private final FilteredList<ConversionEntry> filteredHistory;
    private final ListView<ConversionEntry> historyListView;

    private boolean showingCounters = false;

    /**
     * Constructs a FilterBar with buttons to filter conversion entries by status.
     * 
     * @param filteredHistory - The filtered list of conversion entries to apply
     *                        filters on.
     * @param historyListView - The ListView containing the entries
     */
    public FilterBar(FilteredList<ConversionEntry> filteredHistory, ListView<ConversionEntry> historyListView) {
        this.filteredHistory = filteredHistory;
        this.historyListView = historyListView;

        // Create filter buttons
        allBtn = new ToggleButton("All");
        completeBtn = new ToggleButton("Complete");
        processingBtn = new ToggleButton("Processing");
        failedBtn = new ToggleButton("Failed");

        // Setup toggle group
        ToggleGroup statusGroup = new ToggleGroup();
        allBtn.setToggleGroup(statusGroup);
        completeBtn.setToggleGroup(statusGroup);
        processingBtn.setToggleGroup(statusGroup);
        failedBtn.setToggleGroup(statusGroup);
        allBtn.setSelected(true);

        // Setup filter bar
        filterBar = new HBox(8, allBtn, completeBtn, processingBtn, failedBtn);
        filterBar.getStyleClass().add("filter-bar");

        // Setup event handlers for filter buttons
        setupEventHandlers();

        // Single selection listener that only applies style for index 0
        historyListView.getSelectionModel().getSelectedIndices().addListener((ListChangeListener<Integer>) change -> {
            removeActiveStyleFromAll();
            if (historyListView.getSelectionModel().getSelectedIndices().contains(0)) {
                ConversionEntry firstEntry = historyListView.getItems().get(0);
                if (failedBtn.isSelected() && isFailed(firstEntry)) {
                    failedBtn.getStyleClass().add("active-filter");
                } else if (processingBtn.isSelected() && !firstEntry.isCompleted()) {
                    processingBtn.getStyleClass().add("active-filter");
                } else if (completeBtn.isSelected() && firstEntry.isCompleted() && !isFailed(firstEntry)) {
                    completeBtn.getStyleClass().add("active-filter");
                } else if (allBtn.isSelected()) {
                    allBtn.getStyleClass().add("active-filter");
                }
            }
        });

        // Prevent deselection of toggle buttons
        ToggleButton[] filterButtons = { allBtn, completeBtn, processingBtn, failedBtn };
        for (ToggleButton btn : filterButtons) {
            btn.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
                if (btn.isSelected()) {
                    event.consume();
                }
            });
        }
    }

    /*
     * Sets up event handlers for filter buttons to update the filtered list.
     */
    private void setupEventHandlers() {
        allBtn.setOnAction(e -> {
            removeActiveStyleFromAll();
            filteredHistory.setPredicate(entry -> true);
            clearListViewSelection();
        });

        completeBtn.setOnAction(e -> {
            removeActiveStyleFromAll();
            filteredHistory.setPredicate(entry -> entry.isCompleted() && !isFailed(entry));
            clearListViewSelection();
        });

        processingBtn.setOnAction(e -> {
            removeActiveStyleFromAll();
            filteredHistory.setPredicate(entry -> !entry.isCompleted() && !isFailed(entry));
            clearListViewSelection();
        });

        failedBtn.setOnAction(e -> {
            removeActiveStyleFromAll();
            filteredHistory.setPredicate(this::isFailed);
            clearListViewSelection();
        });
    }

    /**
     * Updates filter button labels with entry counts.
     *
     * @param controller       - Controller for conversion history.
     * @param showCountersItem - Menu item to toggle counts.
     */
    public void updateFilterCounts(ConverterController controller, CheckMenuItem showCountersItem) {
        showingCounters = showCountersItem.isSelected();
        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        int all = controller.getConversionHistory().size();
        int complete = (int) controller.getConversionHistory().stream()
                .filter(e -> e.isCompleted() && !isFailed(e)).count();
        int processing = (int) controller.getConversionHistory().stream()
                .filter(e -> !e.isCompleted() && !isFailed(e)).count();
        int failed = (int) controller.getConversionHistory().stream()
                .filter(this::isFailed).count();

        if (showCountersItem.isSelected()) {
            allBtn.setText(messages.getString("filter.all") + " (" + all + ")");
            completeBtn.setText(messages.getString("filter.complete") + " (" + complete + ")");
            processingBtn.setText(messages.getString("filter.processing") + " (" + processing + ")");
            failedBtn.setText(messages.getString("filter.failed") + " (" + failed + ")");
        } else {
            allBtn.setText(messages.getString("filter.all"));
            completeBtn.setText(messages.getString("filter.complete"));
            processingBtn.setText(messages.getString("filter.processing"));
            failedBtn.setText(messages.getString("filter.failed"));
        }
    }

    /**
     * Updates the filter button labels to the given text from the resource bundle.
     *
     * @param messages - The resource bundle containing the filter button text.
     */
    public void updateLabels(ResourceBundle messages) {
        // Store base texts
        String allText = messages.getString("filter.all");
        String completeText = messages.getString("filter.complete");
        String processingText = messages.getString("filter.processing");
        String failedText = messages.getString("filter.failed");

        // If counters shown, reapply with base texts
        if (showingCounters) {
            ConverterController controller = (ConverterController) historyListView.getProperties().get("controller");
            if (controller != null) {
                int all = controller.getConversionHistory().size();
                int complete = (int) controller.getConversionHistory().stream()
                        .filter(e -> e.isCompleted() && !isFailed(e)).count();
                int processing = (int) controller.getConversionHistory().stream()
                        .filter(e -> !e.isCompleted() && !isFailed(e)).count();
                int failed = (int) controller.getConversionHistory().stream()
                        .filter(this::isFailed).count();

                allBtn.setText(allText + " (" + all + ")");
                completeBtn.setText(completeText + " (" + complete + ")");
                processingBtn.setText(processingText + " (" + processing + ")");
                failedBtn.setText(failedText + " (" + failed + ")");
            }
        } else {
            allBtn.setText(allText);
            completeBtn.setText(completeText);
            processingBtn.setText(processingText);
            failedBtn.setText(failedText);
        }
    }

    /*
     * Resets the filter to show all entries.
     */
    public void resetToAll() {
        allBtn.setSelected(true);
        filteredHistory.setPredicate(entry -> true);
    }

    /**
     * Returns the filter bar HBox.
     *
     * @return - The HBox containing filter buttons.
     */
    public HBox getFilterBar() {
        return filterBar;
    }

    /**
     * Checks if a conversion entry has failed.
     *
     * @param entry - Conversion entry to check.
     * @return - True if the entry has failed, false otherwise.
     */
    private boolean isFailed(ConversionEntry entry) {
        if (entry == null)
            return false;
        if (entry.hasError())
            return true;
        String title = entry.getTitle();
        if (title != null) {
            String lower = title.trim().toLowerCase();
            if (lower.startsWith("error:") || lower.startsWith("erro:"))
                return true;
        }
        String errorLogPath = entry.getErrorLogPath();
        return errorLogPath != null && !errorLogPath.isBlank();
    }

    /*
     * Removes active-filter style class from all filter buttons
     */
    private void removeActiveStyleFromAll() {
        allBtn.getStyleClass().remove("active-filter");
        completeBtn.getStyleClass().remove("active-filter");
        processingBtn.getStyleClass().remove("active-filter");
        failedBtn.getStyleClass().remove("active-filter");
    }

    /*
     * Clears the ListView selection
     */
    private void clearListViewSelection() {
        if (historyListView != null) {
            historyListView.getSelectionModel().clearSelection();
        }
    }
}