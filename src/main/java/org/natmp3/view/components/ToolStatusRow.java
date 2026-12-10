package org.natmp3.view.components;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.scene.paint.Color;

import org.kordamp.ikonli.javafx.FontIcon;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.validation.ToolPathService;
import org.natmp3.controller.services.validation.ToolStatus;

import java.io.File;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;

/**
 * Row component to display status of an external tool (ffmpeg/yt-dlp).
 */
public class ToolStatusRow extends HBox {

    public enum ToolKind { FFMPEG, FFPROBE, YTDLP, DENO }

    private final ToolKind kind;
    private final ToolPathService toolPathService;
    private final Stage parentStage;

    private final Label label;
    private final TextField pathField;
    private final Button actionBtn;
    private final FontIcon icon;
    private final ProgressIndicator loadingIndicator;
    private final Tooltip statusTooltip;
    private final Label statusLabel;
    private long refreshVersion;

    /**
     * Constructor for ToolStatusRow.
     * 
     * @param kind            - The kind of tool (FFMPEG or YTDLP)
     * @param toolPathService - Service to check tool paths and statuses
     * @param parentStage     - The parent stage for file chooser dialogs
     */
    public ToolStatusRow(ToolKind kind, ToolPathService toolPathService, Stage parentStage) {
        super(8);
        this.kind = kind;
        this.toolPathService = toolPathService;
        this.parentStage = parentStage;

        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        String labelKey = switch (kind) {
            case FFMPEG -> "setup.ffmpeg.label";
            case FFPROBE -> "setup.ffprobe.label";
            case YTDLP -> "setup.ytdlp.label";
            case DENO -> "setup.deno.label";
        };

        label = new Label(messages.getString(labelKey) + ":");
        label.setMinWidth(60);
        label.setPrefWidth(60);
        label.setMaxWidth(60);

        String path = switch (kind) {
            case FFMPEG -> toolPathService != null ? toolPathService.getFfmpegPath() : "";
            case FFPROBE -> toolPathService != null ? toolPathService.getFfprobePath() : "";
            case YTDLP -> toolPathService != null ? toolPathService.getYtDlpPath() : "";
            case DENO -> toolPathService != null ? toolPathService.getDenoPath() : "";
        };
        // Path field is not editable and styled as a status display
        pathField = new TextField(path);
        pathField.setEditable(false);
        pathField.getStyleClass().add("setup-status-path");
        pathField.setFocusTraversable(false);
        pathField.setPrefWidth(250);

        // Action button and status icon/label
        actionBtn = new Button();
        icon = new FontIcon();
        loadingIndicator = new ProgressIndicator();
        statusTooltip = new Tooltip();
        StackPane statusIcon = new StackPane(icon, loadingIndicator);
        statusIcon.setMinSize(16, 16);
        statusIcon.setPrefSize(16, 16);
        statusIcon.setMaxSize(16, 16);
        statusIcon.getStyleClass().add("preferences-status-icon");
        Tooltip.install(statusIcon, statusTooltip);
        statusLabel = new Label();

        // Layout setup
        getChildren().addAll(label, pathField, actionBtn, statusIcon, statusLabel);
        getStyleClass().add("setup-status-row");
        setPadding(Insets.EMPTY);
        setAlignment(Pos.CENTER_LEFT);
        setFillHeight(false);

        // HBox.setHgrow(pathField, Priority.ALWAYS);

        actionBtn.setOnAction(e -> handleAction(LanguageConfig.getInstance().getResources()));

        refreshAsync(messages);

        LanguageConfig.getInstance().resourcesProperty().addListener((obs, oldRes, newRes) -> {
            label.setText(newRes.getString(labelKey) + ":");
            refreshAsync(newRes);
        });
    }

    /**
     * Handles action button clicks based on the current status of the tool.
     * 
     * @param messages - Resource bundle for localized strings
     */
    private void handleAction(ResourceBundle messages) {
        if (toolPathService == null || kind == ToolKind.FFPROBE)
            return;
        ToolStatus status = getStatus();
        switch (status) {
            case NOT_FOUND -> {
                FileChooser chooser = new FileChooser();
                String titleKey = switch (kind) {
                    case FFMPEG, FFPROBE -> "setup.select.ffmpeg";
                    case YTDLP -> "setup.select.ytdlp";
                    case DENO -> "setup.select.deno";
                };
                chooser.setTitle(messages.getString(titleKey));
                File sel = chooser.showOpenDialog(parentStage);
                if (sel != null) {
                    String newPath = sel.getAbsolutePath();
                    switch (kind) {
                        case FFMPEG, FFPROBE -> toolPathService.setFfmpegPath(newPath);
                        case YTDLP -> toolPathService.setYtDlpPath(newPath);
                        case DENO -> toolPathService.setDenoPath(newPath);
                    }
                    pathField.setText(newPath);
                    refreshAsync(messages);
                }
            }
            case OUTDATED -> {
                // Future "Update" flow
            }
            default -> {
                /* OK: nothing */ }
        }
    }

    /**
     * Refreshes the UI elements asynchronously based on the current status of the
     * tool.
     * 
     * @param messages - Resource bundle for localized strings
     */
    private void refreshAsync(ResourceBundle messages) {
        long version = ++refreshVersion;
        actionBtn.setVisible(false);
        actionBtn.setManaged(false);
        icon.setVisible(false);
        icon.setManaged(false);
        loadingIndicator.setVisible(true);
        loadingIndicator.setManaged(true);
        statusTooltip.setText(messages.getString("status.loading"));
        statusLabel.setText("");
        statusLabel.setVisible(false);
        statusLabel.setManaged(false);

        CompletableFuture.supplyAsync(this::getStatus)
                .whenComplete((status, error) -> Platform.runLater(() -> {
                    if (version != refreshVersion) {
                        return;
                    }
                    if (error != null) {
                        System.err.println("[ToolStatusRow] Tool status check failed: " + error.getMessage());
                        updateUi(null, LanguageConfig.getInstance().getResources());
                    } else {
                        updateUi(status, LanguageConfig.getInstance().getResources());
                    }
                }));
    }

    /**
     * Updates the UI elements based on the provided tool status.
     * 
     * @param status   - The current status of the tool
     * @param messages - Resource bundle for localized strings
     */
    private void updateUi(ToolStatus status, ResourceBundle messages) {
        String baseKey = switch (kind) {
            case FFMPEG, FFPROBE -> "setup.ffmpeg";
            case YTDLP -> "setup.ytdlp";
            case DENO -> "setup.deno";
        };

        actionBtn.getStyleClass().removeIf(s -> s.startsWith("setup-"));
        icon.getStyleClass().removeIf(s -> s.startsWith("status-"));
        icon.setVisible(true);
        icon.setManaged(true);
        loadingIndicator.setVisible(false);
        loadingIndicator.setManaged(false);
        statusTooltip.setText(messages.getString(status == null ? "setup.status.check_failed" : switch (status) {
            case OK -> "setup.status.ok";
            case NOT_FOUND -> "setup.status.not_found";
            case OUTDATED -> "setup.status.outdated";
        }));
        statusLabel.getStyleClass().removeIf(s -> s.startsWith("setup-status-"));
        statusLabel.setText("");
        statusLabel.setVisible(false);
        statusLabel.setManaged(false);

        if (status == null) {
            actionBtn.setVisible(false);
            actionBtn.setManaged(false);
            icon.setIconLiteral("fas-exclamation-triangle");
            icon.getStyleClass().add("status-warn-icon");
        } else
            switch (status) {
                case OK -> {
                    actionBtn.setVisible(false);
                    actionBtn.setManaged(false);
                    icon.setIconLiteral("fas-check-circle");
                    icon.setIconColor(Color.web("#69c779"));
                    icon.getStyleClass().add("status-ok-icon");
                }
                case NOT_FOUND -> {
                    actionBtn.setVisible(true);
                    actionBtn.setManaged(true);
                    actionBtn.setText(messages.getString(baseKey + ".browse"));
                    icon.setIconLiteral("fas-times-circle");
                    icon.getStyleClass().add("status-error-icon");
                }
                case OUTDATED -> {
                    actionBtn.setVisible(true);
                    actionBtn.setManaged(true);
                    actionBtn.setText(messages.getString(baseKey + ".update"));
                    icon.setIconLiteral("fas-exclamation-triangle");
                    icon.getStyleClass().add("status-warn-icon");
                }
            }

        if (status == null) {
            return;
        }
        String currentPath = switch (kind) {
            case FFMPEG -> toolPathService != null ? toolPathService.getFfmpegPath() : "";
            case FFPROBE -> toolPathService != null ? toolPathService.getFfprobePath() : "";
            case YTDLP -> toolPathService != null ? toolPathService.getYtDlpPath() : "";
            case DENO -> toolPathService != null ? toolPathService.getDenoPath() : "";
        };
        pathField.setText(currentPath);
    }

    /**
     * Gets the current status of the tool based on the tool path service.
     * 
     * @return the current status of the tool
     */
    private ToolStatus getStatus() {
        if (toolPathService == null)
            return ToolStatus.NOT_FOUND;
        return switch (kind) {
            case FFMPEG -> toolPathService.getFfmpegStatus();
            case FFPROBE -> toolPathService.getFfprobeStatus();
            case YTDLP -> toolPathService.getYtDlpStatus();
            case DENO -> toolPathService.getDenoStatus();
        };
    }
}
