package org.natmp3.view.cells.error;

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
import org.natmp3.config.AppConfig;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.models.EntryError;
import org.natmp3.view.dialogs.LogDialog;

import java.util.Locale;
import java.util.ResourceBundle;
import java.util.function.Supplier;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.OverrunStyle;

/**
 * ConversionCellErrorView is a component to display error information for a
 * conversion entry.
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
        HBox.setMargin(errorIcon, new Insets(0, 0, 0, -10));

        errorLabel = new Label();
        errorLabel.setWrapText(false);
        errorLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(errorLabel, Priority.ALWAYS);
        errorLabel.setTextOverrun(OverrunStyle.ELLIPSIS);

        Tooltip.install(errorLabel, errorTooltip);
        Tooltip.install(errorIcon, errorTooltip);

        viewLogsLabel = new Label(LanguageConfig.getInstance().getString("cell.view_logs"));
        viewLogsLabel.getStyleClass().add("view-logs-link");
        viewLogsLabel.setMinWidth(Region.USE_PREF_SIZE);

        retryButton = new Button();
        FontIcon retryIcon = new FontIcon("fas-undo-alt");
        retryIcon.getStyleClass().add("retry-icon");
        retryIcon.setIconSize(34);
        retryButton.setGraphic(retryIcon);
        retryButton.getStyleClass().addAll("folder-btn", "retry-btn");
        retryButton.setFocusTraversable(false);
        retryButton.setTranslateX(14);
        retryButton.setTooltip(new Tooltip(LanguageConfig.getInstance().getString("tooltip.retry")));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Region retrySpacer = new Region();
        retrySpacer.setMinWidth(24);

        errorBox = new HBox(10, errorIcon, errorLabel, spacer, viewLogsLabel, retrySpacer, retryButton);
        errorBox.setAlignment(Pos.CENTER_LEFT);
        errorBox.setPadding(new Insets(0, 0, 0, 24));

        root.getChildren().add(errorBox);
        root.setMinHeight(62);
        root.setPrefHeight(62);
        root.setPadding(new Insets(8, 10, 8, 10));
        root.setAlignment(Pos.CENTER_LEFT);

        viewLogsLabel.setVisible(false);
        viewLogsLabel.setManaged(false);
    }

    /**
     * Sets the error information with "View logs" link and retry button actions.
     * 
     * @param entry         - The conversion entry
     * @param ownerSupplier - Supplies the owner stage
     * @param onRetry       - Callback for retry action
     * @param onLogDeleted  - Callback when log is deleted
     * @param messages      - Resource bundle for i18n
     */
    public void setError(ConversionEntry entry, Supplier<Stage> ownerSupplier, Runnable onRetry,
            Runnable onLogDeleted, ResourceBundle messages) {
        String title = entry != null ? entry.getTitle() : null;
        EntryError code = entry != null ? entry.getErrorCode() : null;
        String localizedDisplay = resolveDisplayText(entry, messages);
        fullRaw = (localizedDisplay != null && !localizedDisplay.isBlank())
                ? localizedDisplay
                : (title != null ? title : "");
        errorTooltip.setText(fullRaw);
        String display = shortenForCell(fullRaw, messages);
        fullSingleLine = toSingleLine(display);
        double currentWidth = resolveWidthPx(null);
        int maxLen = computeErrorCharLimit(currentWidth > 0 ? currentWidth : AppConfig.WINDOW_WIDTH);
        errorLabel.setText(ellipsize(fullSingleLine, maxLen));
        boolean isCancelled = code == EntryError.CANCELLED || looksLikeCancellation(title);
        viewLogsLabel.setText(messages.getString("cell.view_logs"));
        boolean hasFile = entry != null
                && entry.getErrorLogPath() != null
                && !entry.getErrorLogPath().isBlank();
        boolean hasMemory = entry != null
                && entry.getErrorLog() != null
                && !entry.getErrorLog().isBlank();
        boolean hasLog = !isCancelled && (hasFile || hasMemory);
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
            if (onRetry != null)
                onRetry.run();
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
     * Resolves the display text for an error entry using the currently active
     * locale.
     */
    private static String resolveDisplayText(ConversionEntry entry, ResourceBundle messages) {
        if (entry == null) {
            return "";
        }
        EntryError code = entry.getErrorCode();
        if (code != null && messages != null) {
            String key = switch (code) {
                case FILE_MISSING -> "error.file_missing";
                case NO_METADATA -> "error.no_metadata";
                case PROCESSING_FAILED -> "error.processing_failed";
                case CANCELLED -> "error.cancelled";
                case INTERRUPTED -> "error.interrupted";
                case CONVERSION_FAILED -> null;
            };
            if (key != null && messages.containsKey(key)) {
                return messages.getString(key);
            }
        }
        String raw = entry.getTitle();
        if (raw == null || raw.isBlank()) {
            return "";
        }
        if (looksLikeCancellation(raw) && messages != null && messages.containsKey("error.cancelled")) {
            return messages.getString("error.cancelled");
        }
        return raw;
    }

    /**
     * Checks whether an error title looks like a user-cancellation message in any
     * supported locale.
     * 
     * @param raw - The raw error title to check
     * @return true if it looks like a cancellation message, false otherwise
     */
    private static boolean looksLikeCancellation(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String normalized = raw.toLowerCase(Locale.ROOT);
        return normalized.contains("cancelled by user")
                || normalized.contains("cancelada")
                || normalized.contains("cancelado")
                || normalized.contains("cancelled")
                || normalized.contains("canceled")
                || normalized.contains("annul")
                || normalized.contains("abbrechen")
                || normalized.contains("abgebrochen")
                || normalized.contains("キャンセル")
                || normalized.contains("отмен")
                || normalized.contains("取消");
    }

    /**
     * Shortens the error message for display in the cell, while keeping the full
     * message in the tooltip and logs.
     * 
     * @param raw      - The original error message
     * @param messages - The resource bundle containing localized messages
     * @return The shortened error message for display in the cell
     */
    private static String shortenForCell(String raw, ResourceBundle messages) {
        if (raw == null)
            return "";

        String s = raw.trim();
        if (s.isEmpty())
            return "";

        // Detect TikTok 403 errors and return a fixed message instead of the raw log
        boolean isTikTok = containsIgnoreCase(s, "[tiktok]") || containsIgnoreCase(s, "tiktok");
        boolean is403 = containsIgnoreCase(s, "http error 403") || containsIgnoreCase(s, "403: forbidden");

        if (isTikTok && is403) {
            return "ERROR: [TikTok] HTTP 403: Forbidden";
        }

        return s;
    }

    /**
     * Updates the error message display for a cell.
     * 
     * @param cell - The cell to update.
     */
    public void updateForCell(ListCell<?> cell) {
        if (cell == null)
            return;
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
     * @return Character limit used for cell display
     */
    private static int computeErrorCharLimit(double widthPx) {
        int estimatedChars = (int) ((widthPx - 200) / 7.5);
        return Math.max(15, estimatedChars);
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
        if (entry == null)
            return false;
        if (isErrorTitle(entry))
            return true;
        String errorLogPath = entry.getErrorLogPath();
        if (errorLogPath != null && !errorLogPath.isBlank())
            return true;
        String errorLog = entry.getErrorLog();
        return errorLog != null && !errorLog.isBlank();
    }

    /**
     * Updates the error message display based on the given width.
     * 
     * @param widthPx - Available width in pixels.
     */
    public void updateForWidth(double widthPx) {
        if (fullSingleLine == null)
            return;
        int maxLen = computeErrorCharLimit(widthPx);
        errorLabel.setText(ellipsize(fullSingleLine, maxLen));
    }

    /**
     * Converts multi-line text to a single line.
     * 
     * @param text - The input text to convert.
     */
    private static String toSingleLine(String text) {
        if (text == null)
            return "";
        return text.replace('\n', ' ')
                .replace('\r', ' ')
                .replaceAll("\\s+", " ")
                .trim();
    }

    /**
     * Truncates the given text to fit within the specified maximum length, adding
     * "..." if needed.
     * 
     * @param text   - The text to truncate.
     * @param maxLen - The maximum allowed length of the text.
     * @return The truncated text if it exceeds maxLen, otherwise the original text.
     */
    private static String ellipsize(String text, int maxLen) {
        if (text == null)
            return "";
        if (maxLen <= 0 || text.length() <= maxLen)
            return text;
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
        if (title == null)
            return false;
        String v = title.trim().toLowerCase();
        return v.startsWith("error:") || v.startsWith("erro:");
    }

    /**
     * Checks if the given conversion entry indicates an error.
     * 
     * @param entry - The conversion entry to check.
     * @return True if the entry indicates an error, false otherwise.
     */
    public static boolean isErrorTitle(ConversionEntry entry) {
        if (entry == null) {
            return false;
        }
        if (entry.hasError()) {
            return true;
        }
        return isErrorTitle(entry.getTitle());
    }

    /**
     * Checks if the given error message contains the specified needle, ignoring
     * case.
     * 
     * @param s      - The string to search within.
     * @param needle - The substring to search for.
     * @return True if the needle is found in the string, ignoring case, false
     *         otherwise.
     */
    private static boolean containsIgnoreCase(String s, String needle) {
        if (s == null || needle == null)
            return false;
        return s.toLowerCase().contains(needle.toLowerCase());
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