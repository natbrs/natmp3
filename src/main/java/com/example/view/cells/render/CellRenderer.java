package com.example.view.cells.render;

import com.example.controller.models.ConversionEntry;
import com.example.controller.services.media.MediaFileHelper;
import com.example.view.cells.support.CellTextFormat;
import com.example.view.utils.FileSize;
import com.example.view.utils.ImageFx;
import com.example.view.utils.MetadataText;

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

import org.kordamp.ikonli.javafx.FontIcon;

/**
 * CellRenderer: responsible only for rendering (View) the "normal" and "progress" states.
 */
public final class CellRenderer {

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

        public final javafx.scene.control.Button openFolderButton;

        public final ProgressBar progressBar;
        public final Label percentLabel;
        public final Label loadingLabel;

        /** 
         * Constructs a new Parts instance with all necessary UI components.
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

            javafx.scene.control.Button openFolderButton,

            ProgressBar progressBar,
            Label percentLabel,
            Label loadingLabel
        ) {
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
        }
    }

    /**
     * The UI components for the cell.
     */
    private final Parts ui;

    /**
     * Constructs a CellRenderer with the specified UI parts.
     * 
     * @param ui - The UI components for the cell
     */
    public CellRenderer(Parts ui) {
        this.ui = ui;
    }

    /**
     * Renders the cell in its normal state, showing metadata, thumbnail, format, quality, size, etc.
     * 
     * @param cell - The cell to render
     * @param item - The conversion entry containing the data
     */
    public void renderNormal(ListCell<?> cell, ConversionEntry item) {
        if (cell == null || item == null) return;

        // Use MetadataText helpers for consistent "unknown" handling
        String titleText = MetadataText.textOrUnknown(item.getTitle());
        ui.titleValue.setText(titleText);
        ui.titleValue.setTooltip(!MetadataText.isMissing(item.getTitle()) ? new Tooltip(item.getTitle()) : null);

        String artistText = MetadataText.textOrUnknown(item.getArtist());
        ui.artistValue.setText(CellTextFormat.safeGet(artistText));
        ui.artistValue.setTooltip(!MetadataText.isMissing(artistText) ? new Tooltip(artistText) : null);

        String albumText = MetadataText.textOrUnknown(item.getAlbum());
        ui.albumValue.setText(CellTextFormat.safeGet(albumText));
        ui.albumValue.setTooltip(!MetadataText.isMissing(albumText) ? new Tooltip(albumText) : null);

        String yearText = MetadataText.textOrUnknown(item.getYear());
        ui.yearValue.setText(CellTextFormat.safeGet(yearText));
        ui.yearValue.setTooltip(!MetadataText.isMissing(yearText) ? new Tooltip(yearText) : null);

        String genreText = MetadataText.textOrUnknown(item.getGenre());
        ui.genreValue.setMaxWidth(80);
        ui.genreValue.setEllipsisString("...");
        ui.genreValue.setWrapText(false);
        ui.genreValue.setText(genreText);
        ui.genreValue.setTooltip(!MetadataText.isMissing(item.getGenre()) ? new Tooltip(item.getGenre()) : null);

        // Update icon tooltips with metadata (use empty string when missing to avoid null)
        Tooltip.install(ui.titleIcon,  new Tooltip(!MetadataText.isMissing(item.getTitle())  ? item.getTitle()  : ""));
        Tooltip.install(ui.artistIcon, new Tooltip(!MetadataText.isMissing(item.getArtist()) ? item.getArtist() : ""));
        Tooltip.install(ui.albumIcon,  new Tooltip(!MetadataText.isMissing(item.getAlbum())  ? item.getAlbum()  : ""));
        Tooltip.install(ui.yearIcon,   new Tooltip(!MetadataText.isMissing(item.getYear())   ? item.getYear()   : ""));
        Tooltip.install(ui.genreIcon,  new Tooltip(!MetadataText.isMissing(item.getGenre())  ? item.getGenre()  : ""));

        // Title value style (mantém como estava)
        ui.titleValue.getStyleClass().add("title-value");
        ui.titleValue.setStyle("-fx-font-family: 'Noto Sans JP', 'Noto Sans CJK JP', 'Yu Gothic', 'Meiryo', 'Arial Unicode MS', 'sans-serif';");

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

        String size = FileSize.sizeForPath(filePath);
        if (size != null && !size.isBlank()) {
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

        // Right block (button + format) - manter o mesmo padrão da cell
        VBox buttonContainer = new VBox(0);
        buttonContainer.setAlignment(javafx.geometry.Pos.TOP_CENTER);
        buttonContainer.setMinHeight(62);
        buttonContainer.setPrefHeight(62);
        buttonContainer.setMaxHeight(62);

        Region topSpacer = new Region();
        topSpacer.setMinHeight(16);
        topSpacer.setPrefHeight(16);
        topSpacer.setMaxHeight(16);

        buttonContainer.getChildren().clear();
        buttonContainer.getChildren().addAll(topSpacer, ui.openFolderButton, ui.formatLabel);
        VBox.setMargin(ui.formatLabel, new javafx.geometry.Insets(8, 0, 2, 0));

        VBox leftMeta = new VBox(6, ui.titleBox, ui.artistBox, ui.albumBox);
        VBox rightMeta = new VBox(6, ui.yearBox, ui.genreBox, ui.sizeBox);
        leftMeta.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        rightMeta.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        leftMeta.setPrefWidth(180);
        rightMeta.setPrefWidth(100);
        rightMeta.getStyleClass().add("meta-col-right");

        HBox metadataBox = new HBox(40, leftMeta, rightMeta);
        metadataBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        metadataBox.getStyleClass().add("metadata-box");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox.setMargin(ui.thumbnailWrapper, new javafx.geometry.Insets(6, 0, 6, 10));
        HBox.setMargin(buttonContainer, new javafx.geometry.Insets(0, 16, 0, 0));

        ui.hbox.getChildren().clear();
        ui.hbox.getChildren().addAll(ui.thumbnailWrapper, metadataBox, spacer, buttonContainer);

        cell.setGraphic(ui.hbox);
    }

    /**
     * Renders the cell in a "progress" state, showing a loading indicator and progress bar.
     * 
     * @param cell - The ListCell to render
     * @param item - The ConversionEntry to render
     */
    public void renderProgress(ListCell<?> cell, ConversionEntry item) {
        if (cell == null || item == null) return;

        double percent = item.getProgress();
        ui.progressBar.setProgress(percent / 100.0);
        ui.percentLabel.setText(String.format("%.0f%%", percent));
        ui.progressBar.setPrefHeight(13);
        ui.progressBar.setMinHeight(13);
        ui.progressBar.setMaxHeight(13);

        HBox loadingBox = new HBox(ui.loadingLabel);
        loadingBox.setAlignment(javafx.geometry.Pos.CENTER);
        loadingBox.setMinHeight(50);
        loadingBox.setPrefHeight(50);
        loadingBox.setMaxWidth(Double.MAX_VALUE);
        loadingBox.setPadding(javafx.geometry.Insets.EMPTY);

        StackPane progressStack = new StackPane(ui.progressBar, ui.percentLabel);
        progressStack.setAlignment(javafx.geometry.Pos.CENTER);
        progressStack.setMaxWidth(Double.MAX_VALUE);

        VBox vbox = new VBox(loadingBox, progressStack);
        vbox.setSpacing(0);
        vbox.setFillWidth(true);
        vbox.setPadding(javafx.geometry.Insets.EMPTY);
        vbox.setMaxWidth(Double.MAX_VALUE);

        // evita "already bound" ao alternar layouts
        ui.progressBar.prefWidthProperty().unbind();
        ui.progressBar.prefWidthProperty().bind(vbox.widthProperty());

        cell.setGraphic(vbox);
    }

    /**
     * Renders the cell in an empty state, clearing any graphics.
     * 
     * @param cell - The ListCell to clear
     */
    public void renderEmpty(ListCell<?> cell) {
        if (cell == null) return;
        cell.setGraphic(null);
    }
}
