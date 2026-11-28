package org.natmp3.view.cells.build;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import org.kordamp.ikonli.javafx.FontIcon;
import org.natmp3.view.cells.render.CellRenderer;
import org.natmp3.view.components.PlatformBadge;

import java.util.ResourceBundle;

/**
 * Factory responsible for building and configuring the Nodes of the
 * ConversionCell.
 */
public final class CellPartsFactory {

    // Private constructor to prevent instantiation
    private CellPartsFactory() {
    }

    /**
     * Container for all parts of the ConversionCell.
     */
    public static final class Parts {
        // Root
        public final HBox hbox;

        // Thumb
        public final ImageView thumbnailView;
        public final StackPane thumbnailWrapper;
        public final Label durationLabel;

        // Icons
        public final FontIcon titleIcon;
        public final FontIcon artistIcon;
        public final FontIcon albumIcon;
        public final FontIcon yearIcon;
        public final FontIcon genreIcon;

        // Values
        public final Label titleValue;
        public final Label artistValue;
        public final Label albumValue;
        public final Label yearValue;
        public final Label genreValue;

        // Right / file info
        public final Label formatLabel;
        public final Label sizeLabel;
        public final Label qualityLabel;
        public final Region sizeSpacer;

        // Rows
        public final HBox titleBox;
        public final HBox artistBox;
        public final HBox albumBox;
        public final HBox yearBox;
        public final HBox genreBox;
        public final HBox sizeBox;

        // Action button
        public final Button openFolderButton;

        // Progress
        public final ProgressBar progressBar;
        public final Label percentLabel;
        public final Label loadingLabel;

        public final VBox rightBox;

        public final PlatformBadge platformBadge;

        private Parts(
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
                VBox rightBox,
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

            this.rightBox = rightBox;
            this.platformBadge = platformBadge;
        }

        /**
         * Converts this Parts object to a CellRenderer.Parts, which is the actual type
         * used by the CellRenderer.
         * 
         * @return A CellRenderer.Parts object containing the same Nodes as this Parts
         *         object.
         */
        public CellRenderer.Parts toRendererParts() {
            return new CellRenderer.Parts(
                    hbox,
                    thumbnailView,
                    thumbnailWrapper,
                    durationLabel,
                    titleIcon,
                    artistIcon,
                    albumIcon,
                    yearIcon,
                    genreIcon,
                    titleValue,
                    artistValue,
                    albumValue,
                    yearValue,
                    genreValue,
                    formatLabel,
                    sizeLabel,
                    qualityLabel,
                    sizeSpacer,
                    titleBox,
                    artistBox,
                    albumBox,
                    yearBox,
                    genreBox,
                    sizeBox,
                    openFolderButton,
                    progressBar,
                    percentLabel,
                    loadingLabel,
                    platformBadge);
        }
    }

    /**
     * Builds and configures all Nodes for the ConversionCell.
     * 
     * @param messages - Resource bundle with localized strings.
     * @return A Parts object containing all configured Nodes.
     */
    public static Parts create(ResourceBundle messages) {
        String unknown = getOr(messages, "metadata.unknown", "Unknown");
        String loading = getOr(messages, "status.loading", "Loading...");
        String openFolder = getOr(messages, "tooltip.open_folder", "Open folder");

        // Root container
        HBox hbox = new HBox(4);
        hbox.setAlignment(Pos.CENTER_LEFT);

        // Thumb
        ImageView thumb = new ImageView();
        thumb.setFitHeight(54);
        thumb.setFitWidth(54);

        StackPane thumbWrapper = new StackPane(thumb);
        thumbWrapper.setPrefSize(58, 58);
        thumbWrapper.setMinSize(58, 58);
        thumbWrapper.setMaxSize(58, 58);
        thumbWrapper.getStyleClass().add("thumb-wrapper");
        HBox.setMargin(thumbWrapper, new Insets(6, 0, 6, 10));

        Label durationLabel = new Label();
        durationLabel.getStyleClass().add("duration-label");
        durationLabel.setVisible(false);
        // Same height as the platform badge, whatever the text
        durationLabel.setAlignment(Pos.CENTER);
        durationLabel.setMinHeight(PlatformBadge.HEIGHT);
        durationLabel.setPrefHeight(PlatformBadge.HEIGHT);
        durationLabel.setMaxHeight(PlatformBadge.HEIGHT);
        StackPane.setAlignment(durationLabel, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(durationLabel, new Insets(0, 1, 1, 0));
        thumbWrapper.getChildren().add(durationLabel);

        // Platform icon badge at the bottom-left corner of the thumbnail
        PlatformBadge platformBadge = new PlatformBadge();
        StackPane.setAlignment(platformBadge, Pos.BOTTOM_LEFT);
        StackPane.setMargin(platformBadge, new Insets(0, 0, 1, 1));
        thumbWrapper.getChildren().add(platformBadge);

        // Folder button
        Button openFolderButton = new Button();
        FontIcon folderIcon = new FontIcon("far-folder-open");
        folderIcon.getStyleClass().add("folder-icon");
        folderIcon.setIconSize(24);
        openFolderButton.setGraphic(folderIcon);
        openFolderButton.getStyleClass().add("folder-btn");
        openFolderButton.setTooltip(new Tooltip(openFolder));
        HBox.setMargin(openFolderButton, new Insets(0, 12, 0, 0));

        // Icons
        FontIcon titleIcon = new FontIcon("fas-microphone");
        FontIcon artistIcon = new FontIcon("fas-user");
        FontIcon albumIcon = new FontIcon("fas-compact-disc");
        FontIcon yearIcon = new FontIcon("fas-calendar-alt");
        FontIcon genreIcon = new FontIcon("fas-headphones");

        titleIcon.setIconSize(14);
        artistIcon.setIconSize(14);
        albumIcon.setIconSize(14);
        yearIcon.setIconSize(14);
        genreIcon.setIconSize(14);

        // Values
        Label titleValue = new Label(unknown);
        Label artistValue = new Label(unknown);
        Label albumValue = new Label(unknown);
        Label yearValue = new Label(unknown);
        Label genreValue = new Label(unknown);

        titleValue.getStyleClass().add("meta-label");
        artistValue.getStyleClass().add("meta-label");
        albumValue.getStyleClass().add("meta-label");
        yearValue.getStyleClass().add("meta-label-year");
        genreValue.getStyleClass().add("meta-label-genre");

        // Ellipsis/widths
        titleValue.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(titleValue, Priority.ALWAYS);
        titleValue.setEllipsisString("...");

        artistValue.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(artistValue, Priority.ALWAYS);
        artistValue.setEllipsisString("...");

        albumValue.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(albumValue, Priority.ALWAYS);
        albumValue.setEllipsisString("...");

        yearValue.setMinWidth(0);
        yearValue.setMaxWidth(Double.MAX_VALUE);

        // Format/size/quality
        Label formatLabel = new Label();
        formatLabel.getStyleClass().add("format-label");
        formatLabel.setAlignment(Pos.CENTER);

        Label sizeLabel = new Label();
        sizeLabel.getStyleClass().add("format-label");
        sizeLabel.setAlignment(Pos.CENTER);

        Label qualityLabel = new Label();
        qualityLabel.getStyleClass().add("format-label");
        qualityLabel.setAlignment(Pos.CENTER);

        Region sizeSpacer = new Region();
        HBox.setHgrow(sizeSpacer, Priority.ALWAYS);

        // Rows
        HBox titleBox = new HBox(6, titleIcon, titleValue);
        HBox artistBox = new HBox(6, artistIcon, artistValue);
        HBox albumBox = new HBox(6, albumIcon, albumValue);
        HBox yearBox = new HBox(6, yearIcon, yearValue);
        HBox genreBox = new HBox(6, genreIcon, genreValue);

        HBox sizeBox = new HBox(6, qualityLabel, sizeSpacer, formatLabel);
        sizeBox.setAlignment(Pos.CENTER);

        titleBox.getStyleClass().add("meta-box");
        artistBox.getStyleClass().add("meta-box");
        albumBox.getStyleClass().add("meta-box");
        yearBox.getStyleClass().add("meta-box-year");
        genreBox.getStyleClass().add("meta-box-genre");

        VBox rightBox = new VBox(4, openFolderButton, sizeBox);
        rightBox.setAlignment(Pos.TOP_CENTER);

        // Progress
        ProgressBar progressBar = new ProgressBar(0);
        progressBar.setPrefHeight(13);
        progressBar.setMinHeight(13);
        progressBar.setMaxHeight(13);

        Label percentLabel = new Label();
        percentLabel.getStyleClass().add("percent-label");
        percentLabel.setMouseTransparent(true);
        percentLabel.setEllipsisString("...");
        percentLabel.setMaxWidth(Double.MAX_VALUE);

        Label loadingLabel = new Label(loading);

        return new Parts(
                hbox, thumb, thumbWrapper, durationLabel,
                titleIcon, artistIcon, albumIcon, yearIcon, genreIcon,
                titleValue, artistValue, albumValue, yearValue, genreValue,
                formatLabel, sizeLabel, qualityLabel, sizeSpacer,
                titleBox, artistBox, albumBox, yearBox, genreBox, sizeBox,
                openFolderButton, progressBar, percentLabel, loadingLabel, rightBox,
                platformBadge);
    }

    /**
     * Gets a string from the resource bundle with a fallback value.
     * 
     * @param rb       Resource bundle
     * @param key      Key to look up
     * @param fallback Fallback value if key not found or blank
     * @return Localized string or fallback
     */
    private static String getOr(ResourceBundle rb, String key, String fallback) {
        if (rb == null || key == null)
            return fallback;
        try {
            String v = rb.getString(key);
            return (v == null || v.isBlank()) ? fallback : v;
        } catch (Exception ignored) {
            return fallback;
        }
    }
}