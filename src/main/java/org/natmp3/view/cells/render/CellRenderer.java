package org.natmp3.view.cells.render;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ResourceBundle;

import org.kordamp.ikonli.javafx.FontIcon;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.models.MediaPlatform;
import org.natmp3.controller.services.validation.PlatformResolver;
import org.natmp3.controller.services.validation.UrlPlatformResolver;
import org.natmp3.controller.services.media.MediaFileHelper;
import org.natmp3.view.components.PlatformBadge;
import org.natmp3.view.cells.support.CellTextFormat;
import org.natmp3.view.utils.FileSize;
import org.natmp3.view.utils.ImageFx;
import org.natmp3.view.utils.MetadataText;
import org.natmp3.view.utils.PlatformIconProvider;

/**
 * CellRenderer is responsible for rendering the UI components of a cell in the
 * list view.
 */
public final class CellRenderer {

    private static final PlatformResolver DEFAULT_RESOLVER = new UrlPlatformResolver();

    /**
     * All parts of the cell needed for rendering.
     */
    public static final class Parts {
        public final HBox hbox;
        public final ImageView thumbnailView;
        public final StackPane thumbnailWrapper;
        public final Label durationLabel;
        public final FontIcon titleIcon;
        public final FontIcon artistIcon;
        public final FontIcon albumIcon;
        public final FontIcon yearIcon;
        public final FontIcon genreIcon;
        public final Label titleValue;
        public final Label artistValue;
        public final Label albumValue;
        public final Label yearValue;
        public final Label genreValue;
        public final Label formatLabel;
        public final Label sizeLabel;
        public final Label qualityLabel;
        public final Region sizeSpacer;
        public final HBox titleBox;
        public final HBox artistBox;
        public final HBox albumBox;
        public final HBox yearBox;
        public final HBox genreBox;
        public final HBox sizeBox;
        public final Button openFolderButton;
        public final ProgressBar progressBar;
        public final Label percentLabel;
        public final Label loadingLabel;
        public final PlatformBadge platformBadge;

        /**
         * Constructs the parts of the cell needed for rendering.
         */
        public Parts(
                HBox hbox,
                ImageView thumbnailView,
                StackPane thumbnailWrapper,
                Label durationLabel,
                FontIcon titleIcon,
                FontIcon artistIcon,
                FontIcon albumIcon,
                FontIcon yearIcon,
                FontIcon genreIcon,
                Label titleValue,
                Label artistValue,
                Label albumValue,
                Label yearValue,
                Label genreValue,
                Label formatLabel,
                Label sizeLabel,
                Label qualityLabel,
                Region sizeSpacer,
                HBox titleBox,
                HBox artistBox,
                HBox albumBox,
                HBox yearBox,
                HBox genreBox,
                HBox sizeBox,
                Button openFolderButton,
                ProgressBar progressBar,
                Label percentLabel,
                Label loadingLabel,
                PlatformBadge platformBadge) {
            this.hbox = hbox;
            this.thumbnailView = thumbnailView;
            this.thumbnailWrapper = thumbnailWrapper;
            this.durationLabel = durationLabel;
            this.titleIcon = titleIcon;
            this.artistIcon = artistIcon;
            this.albumIcon = albumIcon;
            this.yearIcon = yearIcon;
            this.genreIcon = genreIcon;
            this.titleValue = titleValue;
            this.artistValue = artistValue;
            this.albumValue = albumValue;
            this.yearValue = yearValue;
            this.genreValue = genreValue;
            this.formatLabel = formatLabel;
            this.sizeLabel = sizeLabel;
            this.qualityLabel = qualityLabel;
            this.sizeSpacer = sizeSpacer;
            this.titleBox = titleBox;
            this.artistBox = artistBox;
            this.albumBox = albumBox;
            this.yearBox = yearBox;
            this.genreBox = genreBox;
            this.sizeBox = sizeBox;
            this.openFolderButton = openFolderButton;
            this.progressBar = progressBar;
            this.percentLabel = percentLabel;
            this.loadingLabel = loadingLabel;
            this.platformBadge = platformBadge;
        }
    }

    /**
     * The UI components for the cell.
     */
    private final Parts ui;
    private final PlatformResolver platformResolver;
    private final PlatformIconProvider iconProvider;

    /**
     * Constructs a CellRenderer with the specified UI parts.
     *
     * @param ui - The UI components for the cell
     */
    public CellRenderer(Parts ui) {
        this(ui, DEFAULT_RESOLVER, PlatformIconProvider.shared());
    }

    /**
     * Constructs a CellRenderer with the specified UI parts and default platform
     * resolver and icon provider.
     *
     * @param ui               - The UI components for the cell
     * @param platformResolver - The platform resolver to use
     * @param iconProvider     - The platform icon provider to use
     */
    public CellRenderer(Parts ui, PlatformResolver platformResolver, PlatformIconProvider iconProvider) {
        this.ui = ui;
        this.platformResolver = platformResolver;
        this.iconProvider = iconProvider;
    }

    /**
     * Renders the cell in its normal state, showing metadata, thumbnail, format,
     * quality, size, etc.
     *
     * @param cell - The cell to render
     * @param item - The conversion entry containing the data
     */
    public void renderNormal(ListCell<?> cell, ConversionEntry item) {
        if (cell == null || item == null)
            return;

        final double leftColWidth = 174;
        final double leftLabelMax = 150;
        final double rightColWidth = 86;
        final double rightLabelMax = 58;

        // Use MetadataText helpers for consistent "unknown" handling
        String titleText = MetadataText.textOrUnknown(item.getTitle());
        setEllipsized(ui.titleValue, titleText, leftLabelMax, 55);
        if (!ui.titleValue.getStyleClass().contains("title-value")) {
            ui.titleValue.getStyleClass().add("title-value");
        }
        ui.titleValue.setStyle(
                "-fx-font-family:'Noto Sans JP','Noto Sans CJK JP','Yu Gothic','Meiryo','Arial Unicode MS','sans-serif';");

        String artistText = MetadataText.textOrUnknown(item.getArtist());
        setEllipsized(ui.artistValue, CellTextFormat.safeGet(artistText), leftLabelMax, 36);
        ui.artistValue.setStyle(
                "-fx-font-family:'Segoe UI','Noto Color Emoji','Apple Color Emoji','Segoe UI Emoji',sans-serif;");

        String albumText = MetadataText.textOrUnknown(item.getAlbum());
        setEllipsized(ui.albumValue, CellTextFormat.safeGet(albumText), leftLabelMax, 36);

        String yearText = MetadataText.textOrUnknown(item.getYear());
        setEllipsized(ui.yearValue, CellTextFormat.safeGet(yearText), rightLabelMax, 36);

        String genreText = MetadataText.textOrUnknown(item.getGenre());
        setEllipsized(ui.genreValue, CellTextFormat.safeGet(genreText), rightLabelMax, 36);

        // Update icon tooltips with metadata
        Tooltip.install(ui.titleIcon, new Tooltip(!MetadataText.isMissing(item.getTitle()) ? item.getTitle() : ""));
        Tooltip.install(ui.artistIcon, new Tooltip(!MetadataText.isMissing(item.getArtist()) ? item.getArtist() : ""));
        Tooltip.install(ui.albumIcon, new Tooltip(!MetadataText.isMissing(item.getAlbum()) ? item.getAlbum() : ""));
        Tooltip.install(ui.yearIcon, new Tooltip(!MetadataText.isMissing(item.getYear()) ? item.getYear() : ""));
        Tooltip.install(ui.genreIcon, new Tooltip(!MetadataText.isMissing(item.getGenre()) ? item.getGenre() : ""));

        // Format label
        String filePath = item.getFilePath();
        String ext = (filePath != null) ? MediaFileHelper.getFileExtension(filePath) : null;
        ui.formatLabel.setText(ext != null && !ext.isBlank() ? ext.toUpperCase() : "");

        // Quality + Size
        String displayQ = CellTextFormat.formatQualityForCell(item.getQuality());
        if (displayQ != null && !displayQ.isBlank()) {
            ui.qualityLabel.setText(displayQ);
            ui.qualityLabel.setVisible(true);
            ui.qualityLabel.setTooltip(new Tooltip(displayQ));
        } else {
            ui.qualityLabel.setText("");
            ui.qualityLabel.setVisible(false);
            ui.qualityLabel.setTooltip(null);
        }

        String size = item.getSizeDisplay();
        if (size == null || size.isBlank()) {
            size = FileSize.getFileSize(filePath, item.getTitle());
        }
        if (size != null && !size.isBlank()) {
            item.setSizeDisplay(size);
            ui.sizeLabel.setText(size);
            ui.sizeLabel.setVisible(true);
            ui.sizeLabel.setTooltip(new Tooltip(size));
        } else {
            ui.sizeLabel.setText("");
            ui.sizeLabel.setVisible(false);
            ui.sizeLabel.setTooltip(null);
        }

        // Thumbnail + duration
        if (item.getThumbnail() != null) {
            try {
                Image croppedImage = ImageFx.cropCenterSquare(item.getThumbnail());
                ui.thumbnailView.setImage(croppedImage);
            } catch (Exception e) {
                ui.thumbnailView.setImage(null);
            }
        } else {
            ui.thumbnailView.setImage(null);
        }

        ui.openFolderButton.setDisable(false);

        if (item.getDuration() != null && !item.getDuration().isEmpty()) {
            ui.durationLabel.setText(item.getDuration());
            ui.durationLabel.setVisible(true);
        } else {
            ui.durationLabel.setVisible(false);
        }

        // Platform icon
        MediaPlatform platform = platformResolver.resolve(item.getYoutubeUrl());
        ui.platformBadge.show(platform, iconProvider.iconFor(platform).orElse(null));

        ui.sizeBox.getChildren().clear();
        ui.sizeBox.getChildren().addAll(ui.qualityLabel, ui.sizeLabel, ui.formatLabel);
        ui.sizeBox.setAlignment(Pos.CENTER_RIGHT);
        ui.sizeBox.setSpacing(8);
        ui.sizeBox.setMinWidth(Region.USE_PREF_SIZE);
        ui.sizeBox.setPrefWidth(Region.USE_COMPUTED_SIZE);
        ui.sizeBox.setMaxWidth(Region.USE_COMPUTED_SIZE);

        for (Label label : new Label[] { ui.qualityLabel, ui.sizeLabel, ui.formatLabel }) {
            label.setMinWidth(Region.USE_PREF_SIZE);
            label.setPrefWidth(Region.USE_COMPUTED_SIZE);
            label.setMaxWidth(Double.MAX_VALUE);
            label.setWrapText(false);
            label.setEllipsisString("");
        }

        ui.openFolderButton.setTranslateY(0);
        ui.openFolderButton.setTranslateX(-6);
        VBox.setMargin(ui.openFolderButton, new Insets(9, 0, 0, 0));
        VBox.setMargin(ui.sizeBox, new Insets(10, 0, 0, 0));

        VBox buttonContainer = new VBox(0);
        buttonContainer.setAlignment(Pos.TOP_RIGHT);
        buttonContainer.setMinWidth(Region.USE_PREF_SIZE);
        buttonContainer.setPrefWidth(Region.USE_COMPUTED_SIZE);
        buttonContainer.setMaxWidth(Region.USE_COMPUTED_SIZE);

        Region topSpacer = new Region();
        topSpacer.setMinHeight(10);
        topSpacer.setPrefHeight(10);
        topSpacer.setMaxHeight(10);

        buttonContainer.getChildren().clear();
        buttonContainer.getChildren().addAll(topSpacer, ui.openFolderButton, ui.sizeBox);

        VBox leftMeta = new VBox(6, ui.titleBox, ui.artistBox, ui.albumBox);
        VBox rightMeta = new VBox(6, ui.yearBox, ui.genreBox);
        leftMeta.setAlignment(Pos.CENTER_LEFT);
        rightMeta.setAlignment(Pos.CENTER_LEFT);

        for (HBox box : new HBox[] { ui.titleBox, ui.artistBox, ui.albumBox, ui.yearBox, ui.genreBox }) {
            box.setAlignment(Pos.CENTER_LEFT);
            box.setSpacing(4);
        }

        HBox.setMargin(rightMeta, new Insets(-24, 0, 0, 0));
        HBox.setMargin(ui.yearValue, Insets.EMPTY);
        HBox.setMargin(ui.genreValue, Insets.EMPTY);

        for (HBox box : new HBox[] { ui.titleBox, ui.artistBox, ui.albumBox }) {
            box.setMinWidth(0);
            box.setPrefWidth(leftColWidth);
            box.setMaxWidth(leftColWidth);
            HBox.setHgrow(box, Priority.NEVER);
        }

        for (HBox box : new HBox[] { ui.yearBox, ui.genreBox }) {
            box.setMinWidth(0);
            box.setPrefWidth(rightColWidth);
            box.setMaxWidth(rightColWidth);
            HBox.setHgrow(box, Priority.NEVER);
        }

        leftMeta.setMinWidth(leftColWidth);
        leftMeta.setPrefWidth(leftColWidth);
        leftMeta.setMaxWidth(leftColWidth);

        rightMeta.setMinWidth(rightColWidth);
        rightMeta.setPrefWidth(rightColWidth);
        rightMeta.setMaxWidth(rightColWidth);

        if (!rightMeta.getStyleClass().contains("meta-col-right")) {
            rightMeta.getStyleClass().add("meta-col-right");
        }

        HBox metadataBox = new HBox(4, leftMeta, rightMeta);
        metadataBox.setAlignment(Pos.CENTER_LEFT);
        if (!metadataBox.getStyleClass().contains("metadata-box")) {
            metadataBox.getStyleClass().add("metadata-box");
        }

        Region spacer = new Region();
        spacer.setMinWidth(8);
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox.setMargin(ui.thumbnailWrapper, new Insets(6, 0, 6, 10));
        HBox.setMargin(metadataBox, new Insets(0, 0, 0, 2));
        HBox.setMargin(buttonContainer, new Insets(0, 2, 0, 0));

        ui.yearBox.setAlignment(Pos.CENTER_LEFT);
        ui.genreBox.setAlignment(Pos.CENTER_LEFT);

        ui.hbox.setAlignment(Pos.CENTER_LEFT);
        ui.hbox.getChildren().clear();
        ui.hbox.getChildren().addAll(
                ui.thumbnailWrapper, metadataBox, spacer, buttonContainer);

        cell.setGraphic(ui.hbox);
    }

    /**
     * Renders the cell in a "progress" state, showing a loading indicator and
     * progress bar.
     *
     * @param cell - The ListCell to render
     * @param item - The ConversionEntry to render
     */
    public void renderProgress(ListCell<?> cell, ConversionEntry item) {
        if (cell == null || item == null)
            return;

        double percent = item.getProgress();
        ui.progressBar.setProgress(percent / 100.0);
        ui.percentLabel.setText(String.format("%.0f%%", percent));
        ui.progressBar.setPrefHeight(13);
        ui.progressBar.setMinHeight(13);
        ui.progressBar.setMaxHeight(13);
        ui.progressBar.setMaxWidth(Double.MAX_VALUE);

        StringBuilder info = new StringBuilder(String.format("%.0f%%", percent));

        String speed = item.getDownloadSpeed();
        if (speed != null && !speed.isBlank()) {
            info.append(" - ").append(speed);
        }

        String eta = item.getEta();
        if (eta != null && !eta.isBlank()) {
            String etaPrefix = resolveEtaLabel();
            info.append(" - ").append(etaPrefix).append(" ").append(eta);
        }

        ui.percentLabel.setText(info.toString());
        ui.percentLabel.setAlignment(Pos.CENTER);
        HBox loadingBox = new HBox(ui.loadingLabel);
        loadingBox.setAlignment(Pos.CENTER);
        loadingBox.setMinHeight(50);
        loadingBox.setPrefHeight(50);
        loadingBox.setMaxWidth(Double.MAX_VALUE);

        StackPane progressStack = new StackPane(ui.progressBar, ui.percentLabel);
        progressStack.setAlignment(Pos.CENTER);
        progressStack.setMaxWidth(Double.MAX_VALUE);
        progressStack.prefWidthProperty().bind(cell.widthProperty());

        VBox vbox = new VBox(loadingBox, progressStack);
        vbox.setSpacing(0);
        vbox.setFillWidth(true);
        vbox.setMaxWidth(Double.MAX_VALUE);
        vbox.prefWidthProperty().bind(cell.widthProperty());

        ui.progressBar.prefWidthProperty().unbind();
        ui.progressBar.prefWidthProperty().bind(cell.widthProperty());

        cell.setGraphic(vbox);
    }

    /**
     * Resolves the ETA label from the resource bundle or returns a default value.
     *
     * @return The localized ETA label or "ETA" if not found
     */
    private static String resolveEtaLabel() {
        try {
            ResourceBundle messages = LanguageConfig.getInstance().getResources();
            if (messages != null && messages.containsKey("progress.eta")) {
                String value = messages.getString("progress.eta");
                if (value != null && !value.isBlank()) {
                    return value.trim();
                }
            }
        } catch (Exception ignored) {
        }
        return "ETA";
    }

    /**
     * Renders the cell in an empty state, clearing any graphics.
     *
     * @param cell - The ListCell to clear
     */
    public void renderEmpty(ListCell<?> cell) {
        if (cell == null)
            return;
        cell.setGraphic(null);
    }

    /**
     * Sets the label text with ellipsis if it exceeds the maximum width and adds a
     * tooltip with the full text.
     *
     * @param label    - The Label to set
     * @param fullText - The full text to display
     * @param maxWidth - The maximum width of the label
     */
    private static void setEllipsized(Label label, String fullText, double maxWidth, int maxChars) {
        if (label == null)
            return;

        String text = fullText != null ? fullText : "";
        label.setWrapText(false);
        label.setEllipsisString("...");
        label.setMinWidth(0);
        label.setPrefWidth(maxWidth);
        label.setMaxWidth(maxWidth);
        label.setMaxSize(maxWidth, Region.USE_PREF_SIZE);

        String display = text;
        if (maxChars > 0 && display.length() > maxChars) {
            display = display.substring(0, maxChars - 1) + "…";
        }
        label.setText(display);

        if (!text.isBlank() && !MetadataText.isMissing(text)) {
            label.setTooltip(new Tooltip(text));
        } else {
            label.setTooltip(null);
        }
    }
}