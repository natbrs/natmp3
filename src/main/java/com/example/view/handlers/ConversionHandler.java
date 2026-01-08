package com.example.view.handlers;

import com.example.controller.ConverterController;
import com.example.controller.models.ConversionEntry;
import com.example.controller.services.validation.UrlValidator;
import com.example.config.LanguageConfig;
import com.example.view.dialogs.DuplicateDialog;

import javafx.scene.control.*;
import javafx.stage.Stage;

import java.util.ResourceBundle;
import java.util.function.BiConsumer;

/*
 * ConversionHandler class to manage conversion processes.
 */
public class ConversionHandler {
    private final ConverterController converterController;
    private String downloadDirectory;
    private final BiConsumer<Stage, Dialog<?>> centerDialogFunction;
    private final UrlValidator urlValidator = new UrlValidator();

    /**
     * Constructor for ConversionHandler.
     *
     * @param converterController - The controller managing conversions
     * @param downloadDirectory - The initial download directory
     * @param centerDialogFunction - Function to center dialogs
     */
    public ConversionHandler(ConverterController converterController, String downloadDirectory,
        BiConsumer<Stage, Dialog<?>> centerDialogFunction) {
        this.converterController = converterController;
        this.downloadDirectory = downloadDirectory;
        this.centerDialogFunction = centerDialogFunction;
    }

    /**
     * Sets the download directory.
     *
     * @param downloadDirectory - The new download directory
     */
    public void setDownloadDirectory(String downloadDirectory) {
        this.downloadDirectory = downloadDirectory;
    }

    /*
     * Gets the current download directory.
     */
    public String getDownloadDirectory() {
        return downloadDirectory;
    }

    /**
     * Handles the conversion process based on the URL and format.
     *
     * @param youtubeUrl - The YouTube URL to convert
     * @param audioFormat - The desired audio format
     * @param primaryStage - The primary stage of the application
     */
    public void handleConvert(String youtubeUrl, String audioFormat, Stage primaryStage) {
        handleConvert(youtubeUrl, audioFormat, "Best", primaryStage);
    }

    /**
     * Handles the conversion process with quality selection.
     *
     * @param youtubeUrl - The YouTube URL to convert
     * @param format - The desired format (audio or video)
     * @param quality - The selected quality
     * @param primaryStage - The primary stage of the application
     */
    public void handleConvert(String youtubeUrl, String format, String quality, Stage primaryStage) {
        if (!isValidUrl(youtubeUrl)) {
            showInvalidUrlAlert(primaryStage);
            return;
        }
        boolean isVideoFormat = format.equalsIgnoreCase("mp4") || format.equalsIgnoreCase("mkv")
                || format.equalsIgnoreCase("avi") || format.equalsIgnoreCase("mov");
        boolean isPlaylist = converterController.isPlaylistUrl(youtubeUrl);

        if (!isPlaylist) {
            String normUrl = urlValidator.normalizeUrl(youtubeUrl);
            if (hasExistingFailed(normUrl, format, quality)) {
                DuplicateDialog.show(null, format, () -> {
                    try { com.example.view.utils.OsActions.openFolder(new java.io.File(getDownloadDirectory())); } catch (Exception ignored) {}
                });
                return;
            }
        }

        if (isPlaylist) {
            showPlaylistDialog(youtubeUrl, format, quality, primaryStage, isVideoFormat);
        } else {
            if (isVideoFormat) {
                converterController.convertToMedia(youtubeUrl, getDownloadDirectory(), format, quality);
            } else {
                converterController.convertToAudio(youtubeUrl, getDownloadDirectory(), format, quality);
            }
        }
    }

    /**
     * Checks for existing failed or cancelled conversion entries.
     * 
     * @param url - Normalized YouTube URL
     * @param format - Conversion format
     * @param quality - Conversion quality
     * @return true if a failed or cancelled entry exists; false otherwise
     */
    private boolean hasExistingFailed(String url, String format, String quality) {
        if (url == null) return false;
        String normalizedUrl = urlValidator.normalizeUrl(url);
        String wantedQ = normalizeQuality(quality);

        for (ConversionEntry e : converterController.getConversionHistory()) { 
            String entryUrl = urlValidator.normalizeUrl(e.getYoutubeUrl());
            if (entryUrl == null || !entryUrl.equalsIgnoreCase(normalizedUrl)) continue;

            // compare format
            String entryFormat = e.getFormat() != null ? e.getFormat()
                    : com.example.controller.services.conversion.ConversionDuplicator.detectFormatFromEntry(e);
            if (!format.equalsIgnoreCase(entryFormat)) continue;

            // compare quality
            String entryQ = normalizeQuality(e.getQuality());
            if (!equalsIgnoreCaseSafe(wantedQ, entryQ)) continue;

            String t = e.getTitle();
            if (t != null && (t.startsWith("Error:") || t.startsWith("Erro:"))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Normalizes quality strings for comparison.
     * 
     * @param q - Quality string
     */
    private String normalizeQuality(String q) {
        if (q == null || q.isBlank()) return "best";
        String v = q.trim().toLowerCase();

        // "Best ( ... )" -> extrai interno
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^best\\s*\\(([^)]+)\\)\\s*$", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(v);
        if (m.find()) v = m.group(1).trim();

        // "1080p+" -> "1080p"
        v = v.replaceAll("(\\d{3,4})p\\s*\\+$", "$1p");

        v = v.replaceAll("\\s+", " ");
        if (v.startsWith("best")) return "best";
        return v;
    }

    /**
     * Compares two strings for equality, ignoring case and handling nulls.
     * 
     * @param a - first string
     * @param b - second string
     */
    private boolean equalsIgnoreCaseSafe(String a, String b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        return a.equalsIgnoreCase(b);
    }


    /**
     * Validates if the input is a valid URL.
     *
     * @param url - The URL to validate
     * @return true if valid URL, false otherwise
     */
    private boolean isValidUrl(String url) {
        if (url == null) return false;
        url = url.trim();
        if (url.isEmpty()) return false;
        return urlValidator.isValidUrl(url);
    }

    /**
     * Shows an alert for invalid URL input.
     *
     * @param primaryStage - The primary stage for centering the dialog
     */
    private void showInvalidUrlAlert(Stage primaryStage) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(messages.getString("alert.invalid_url.title"));
        alert.setHeaderText(messages.getString("alert.invalid_url.header"));
        alert.setContentText(messages.getString("alert.invalid_url.content"));

        if (centerDialogFunction != null) {
            centerDialogFunction.accept(primaryStage, alert);
        }
        alert.showAndWait();
    }

    /**
     * Shows a dialog to choose between converting all tracks/videos or just the current one.
     *
     * @param youtubeUrl - The YouTube URL
     * @param audioFormat - The desired format
     * @param quality - The selected quality
     * @param primaryStage - The primary stage
     * @param isVideoFormat - Whether the format is video
     */
    private void showPlaylistDialog(String youtubeUrl, String audioFormat, String quality, Stage primaryStage, boolean isVideoFormat) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Playlist detected");
        confirm.setHeaderText("This is a playlist.");
        String contentText = isVideoFormat ?
            "Do you want to convert ALL videos in the playlist or just the current one?" :
            "Do you want to convert ALL tracks in the playlist or just the current one?";
        confirm.setContentText(contentText);
        ButtonType allBtn = new ButtonType(isVideoFormat ? "All videos" : "All tracks", ButtonBar.ButtonData.YES);
        ButtonType oneBtn = new ButtonType(isVideoFormat ? "Just this video" : "Just this track", ButtonBar.ButtonData.NO);
        ButtonType cancelBtn = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        confirm.getButtonTypes().setAll(allBtn, oneBtn, cancelBtn);

        ButtonType result = confirm.showAndWait().orElse(cancelBtn);
        if (result != cancelBtn) {
            if (result == allBtn) {
                if (isVideoFormat) {
                    converterController.convertToMedia(youtubeUrl, downloadDirectory, audioFormat, quality);
                } else {
                    converterController.convertToAudio(youtubeUrl, downloadDirectory, audioFormat, quality);
                }
            } else if (result == oneBtn) {
                String singleVideoUrl = removePlaylistParameters(youtubeUrl);
                if (isVideoFormat) {
                    converterController.convertToMediaSingle(singleVideoUrl, downloadDirectory, audioFormat, quality);
                } else {
                    converterController.convertToAudioSingle(singleVideoUrl, downloadDirectory, audioFormat, quality);
                }
            }
        }
    }

    /**
     * Removes playlist parameters to convert only a single video.
     *
     * @param url - Original playlist URL
     * @return URL without playlist parameters
     */
    private String removePlaylistParameters(String url) {
        if (url.contains("youtube.com")) {
            if (url.contains("&list=")) {
                url = url.substring(0, url.indexOf("&list="));
            }
            if (url.contains("?list=")) {
                url = url.substring(0, url.indexOf("?list="));
            }
        }
        return url;
    }
}