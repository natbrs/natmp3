package com.example.view.cells.error;

import com.example.config.AppConfig;
import com.example.config.LanguageConfig;
import com.example.controller.models.ConversionEntry;
import com.example.view.dialogs.LogDialog;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.scene.Scene;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.stage.Window;

import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ResourceBundle;
import java.util.function.Supplier;
import javafx.beans.value.ChangeListener;
import javafx.scene.control.OverrunStyle;

/**
 * ConversionCellErrorView is a component to display error information for a conversion entry.
 */
public final class CellErrorView {
    private final VBox root = new VBox();
    private final HBox errorBox;
    private final FontIcon errorIcon;
    private final Label errorLabel;
    private final Tooltip errorTooltip = new Tooltip();

    private final Label viewLogsLabel;
    private final Button retryButton;

    private String fullSingleLine;
    private String fullRaw;

    private static final String KEY_WIDTH_LISTENER = "errorView.widthListener";

    /**
     * Constructs a CellErrorView with error display and retry controls.
     */
    public CellErrorView() {
        errorIcon = new FontIcon("fas-exclamation-circle");
        errorIcon.getStyleClass().add("error-icon");
        HBox.setMargin(errorIcon, new javafx.geometry.Insets(0, 0, 0, -10));

        errorLabel = new Label();
        errorLabel.setWrapText(false);
        errorLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(errorLabel, Priority.ALWAYS);

        errorLabel.setTextOverrun(OverrunStyle.ELLIPSIS);

        viewLogsLabel = new Label("View logs");
        viewLogsLabel.getStyleClass().add("view-logs-link");
        viewLogsLabel.setMinWidth(Region.USE_PREF_SIZE);

        retryButton = new Button();
        FontIcon retryIcon = new FontIcon("fas-undo-alt");
        retryIcon.getStyleClass().add("retry-icon");
        retryIcon.setIconSize(32);
        retryButton.setGraphic(retryIcon);
        retryButton.getStyleClass().addAll("folder-btn", "retry-btn");
        retryButton.setFocusTraversable(false);
        retryButton.setTooltip(new Tooltip(LanguageConfig.getInstance().getString("tooltip.retry")));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Region retrySpacer = new Region();
        retrySpacer.setMinWidth(24);

        errorBox = new HBox(10, errorIcon, errorLabel, spacer, viewLogsLabel, retrySpacer, retryButton);
        errorBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        errorBox.setPadding(new javafx.geometry.Insets(0, 0, 0, 24));

        root.getChildren().add(errorBox);
        root.setMinHeight(62);
        root.setPrefHeight(62);
        root.setPadding(new javafx.geometry.Insets(8, 10, 8, 10));
        root.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        viewLogsLabel.setVisible(false);
        viewLogsLabel.setManaged(false);
    }

    /**
     * Sets the error information with "View logs" link and retry button actions.
     * 
     * @param entry - The conversion entry
     * @param ownerSupplier - Supplies the owner stage
     * @param onRetry - Callback for retry action
     * @param onLogDeleted - Callback when log is deleted
     * @param messages - Resource bundle for i18n
     */
    public void setError(ConversionEntry entry,
                        Supplier<Stage> ownerSupplier,
                        Runnable onRetry,
                        Runnable onLogDeleted,
                        ResourceBundle messages) {
        String title = entry != null ? entry.getTitle() : null;
        fullRaw = title != null ? title : "";
        fullSingleLine = toSingleLine(fullRaw);
        errorTooltip.setText(fullRaw);

        // label "View logs" (i18n)
        String viewLogsText = (messages != null && messages.containsKey("label.view_logs"))
            ? messages.getString("label.view_logs")
            : "View logs";
        viewLogsLabel.setText(viewLogsText);

        boolean isCancelled = "Error: Conversion cancelled by user.".equals(title);
        boolean hasLog = !isCancelled && entry != null && (
            (entry.getErrorLogPath() != null && !entry.getErrorLogPath().isBlank())
                || (entry.getErrorLog() != null && !entry.getErrorLog().isBlank())
        );
        viewLogsLabel.setVisible(hasLog);
        viewLogsLabel.setManaged(hasLog);
        if (hasLog) {
            viewLogsLabel.setOnMouseClicked(e -> {
                Stage owner = ownerSupplier != null ? ownerSupplier.get() : null;
                String log = entry.getErrorLog() != null && !entry.getErrorLog().isEmpty()
                    ? entry.getErrorLog()
                    : LogDialog.readLogFile(entry.getErrorLogPath());

                LogDialog.show(owner, log, entry, onLogDeleted);
            });
        } else {
            viewLogsLabel.setOnMouseClicked(null);
        }
        retryButton.setOnAction(e -> {
            if (onRetry != null) onRetry.run();
        });
    }

    /**
     * Resolves the width in pixels for the given cell.
     * 
     * @param cell - The cell to resolve the width for.
     * @return The resolved width in pixels.
     */
    private static double resolveWidthPx(ListCell<?> cell) {
        double w = 0;
        if (cell != null) {
            ListView<?> lv = cell.getListView();
            if (lv != null) {
                w = lv.getWidth() > 0 ? lv.getWidth() : lv.getPrefWidth();
            }
            Scene scene = cell.getScene();
            if (w <= 0 && scene != null) {
                Window win = scene.getWindow();
                if (win != null) {
                    w = win.getWidth();
                }
            }
        }
        if (w <= 0) {
            w = AppConfig.WINDOW_WIDTH;
        }
        return w;
    }

    /**
     * Updates the error message display for a cell.
     * 
     * @param cell - The cell to update.
     */
    public void updateForCell(ListCell<?> cell) {
        if (cell == null) return;
        if (!cell.getProperties().containsKey(KEY_WIDTH_LISTENER)) {
            ChangeListener<Number> l = (obs, o, n) -> updateForWidth(resolveWidthPx(cell));
            cell.getProperties().put(KEY_WIDTH_LISTENER, l);
            cell.widthProperty().addListener(l);
        }

        updateForWidth(resolveWidthPx(cell));
    }

    /**
     * Computes the character limit for error message display.
     * 
     * @param widthPx - Available width in pixels
     * @return Character limit based on width
     */
    private static int computeErrorCharLimit(double widthPx) {
        double w = widthPx > 0 ? widthPx : AppConfig.WINDOW_WIDTH;
        double scale = w / (double) AppConfig.WINDOW_WIDTH;
        int base = 140;
        int limit = (int) Math.round(base * scale);
        if (limit < 40)  limit = 40;
        if (limit > 260) limit = 260;
        return limit;
    }

    /**
     * Clears the error view, resetting all labels and buttons.
     */
    public void clear() {
        fullSingleLine = null;
        fullRaw = null;
        errorLabel.setText("");
        errorTooltip.setText("");
        viewLogsLabel.setVisible(false);
        viewLogsLabel.setManaged(false);
        viewLogsLabel.setOnMouseClicked(null);
        retryButton.setOnAction(null);
    }

    /**
     * Checks if a conversion entry has failed.
     * 
     * @param entry - The conversion entry
     * @return true if failed, false otherwise
     */
    public static boolean isFailedEntry(ConversionEntry entry) {
        if (entry == null) return false;
        if (isErrorTitle(entry.getTitle())) return true;
        String errorLogPath = entry.getErrorLogPath();
        if (errorLogPath != null && !errorLogPath.isBlank()) return true;
        String errorLog = entry.getErrorLog();
        return errorLog != null && !errorLog.isBlank();
    }

    /**
     * Updates the error message display based on the given width.
     * 
     * @param widthPx - Available width in pixels.
     */
    public void updateForWidth(double widthPx) {
        if (fullSingleLine == null) return;
        int maxLen = computeErrorCharLimit(widthPx);
        errorLabel.setText(ellipsize(fullSingleLine, maxLen));
    }

    /**
     * Converts multi-line text to a single line.
     * 
     * @param text - The input text to convert.
     */
    private static String toSingleLine(String text) {
        if (text == null) return "";
        return text.replace('\n', ' ')
            .replace('\r', ' ')
            .replaceAll("\\s+", " ")
            .trim();
    }

    /**
     * Truncates the given text to fit within the specified maximum length, adding "..." if needed.
     * 
     * @param text - The text to truncate.
     * @param maxLen - The maximum allowed length of the text.
     * @return The truncated text if it exceeds maxLen, otherwise the original text.
     */
    private static String ellipsize(String text, int maxLen) {
        if (text == null) return "";
        if (maxLen <= 0 || text.length() <= maxLen) return text;
        int cutLen = Math.max(0, maxLen - 3);
        String cut = text.substring(0, cutLen).trim();
        return cut + "...";
    }

    /**
     * Checks if the given title indicates an error.
     * 
     * @param title - The title to check.
     * @return True if the title indicates an error, false otherwise.
     */
    public static boolean isErrorTitle(String title) {
        if (title == null) return false;
        String v = title.trim().toLowerCase();
        return v.startsWith("error:") || v.startsWith("erro:");
    }

    /**
     * Returns the root node of this error view.
     *
     * @return the root node
     */
    public Node getNode() {
        return root;
    }
}