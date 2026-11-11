package org.natmp3.view.handlers;

import javafx.scene.control.*;
import javafx.stage.Stage;

import java.io.File;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.conversion.ConversionDuplicator;
import org.natmp3.controller.services.validation.UrlValidator;
import org.natmp3.view.dialogs.DuplicateDialog;
import org.natmp3.view.dialogs.ImageUrlDialog;
import org.natmp3.view.dialogs.PlatformWarningDialog;
import org.natmp3.view.dialogs.PlaylistDialog;
import org.natmp3.view.utils.OsActions;

/*
 * ConversionHandler class to manage conversion processes.
 */
public class ConversionHandler {
    private final ConverterController converterController;
    private String downloadDirectory;
    private final BiConsumer<Stage, Dialog<?>> centerDialogFunction;
    private final UrlValidator urlValidator = new UrlValidator();

    /**
     * Handles the conversion process with quality selection.
     *
     * @param youtubeUrl   - The YouTube URL to convert
     * @param format       - The desired format (audio or video)
     * @param quality      - The selected quality
     * @param primaryStage - The primary stage of the application
     */
    public void handleConvert(String youtubeUrl, String format, String quality, Stage primaryStage) {

        // Validate URL input
        if (youtubeUrl == null || youtubeUrl.trim().isEmpty()) {
            showInvalidUrlAlert(primaryStage);
            return;
        }

        // Block direct image URLs
        if (urlValidator.isImageUrl(youtubeUrl)) {
            showImageNotSupportedAlert(primaryStage);
            return;
        }

        // Validate if it's a supported platform URL
        if (!isValidUrl(youtubeUrl)) {
            showInvalidUrlAlert(primaryStage);
            return;
        }

        // Generic platform instability warning (non-blocking, once per
        // platform/session)
        if (urlValidator.shouldShowStabilityWarning(youtubeUrl)) {
            String platformName = urlValidator.extractPlatformName(youtubeUrl);
            PlatformWarningDialog.showOnce(primaryStage, platformName, centerDialogFunction);
        }

        // Detect type before pre-check
        boolean isVideoFormat = format.equalsIgnoreCase("mp4")
                || format.equalsIgnoreCase("mkv")
                || format.equalsIgnoreCase("avi")
                || format.equalsIgnoreCase("mov");
        boolean isPlaylist = converterController.isPlaylistUrl(youtubeUrl);

        // Pre-check with yt-dlp ONLY for simple URLs (not playlist)
        if (!isPlaylist && !converterController.canConvertUrl(youtubeUrl)) {
            showImageNotSupportedAlert(primaryStage);
            return;
        }

        // Check for existing failed or cancelled conversions
        if (!isPlaylist) {
            String normUrl = urlValidator.normalizeUrl(youtubeUrl);
            if (hasExistingFailed(normUrl, format, quality)) {
                DuplicateDialog.show(null, format, () -> {
                    try {
                        OsActions.openFolder(new File(getDownloadDirectory()));
                    } catch (Exception ignored) {
                    }
                });
                return;
            }
        }

        // Playlist vs single video (rest of the method as it was)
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
     * @param url     - Normalized YouTube URL
     * @param format  - Conversion format
     * @param quality - Conversion quality
     * @return true if a failed or cancelled entry exists; false otherwise
     */
    private boolean hasExistingFailed(String url, String format, String quality) {
        if (url == null)
            return false;
        String normalizedUrl = urlValidator.normalizeUrl(url);
        String wantedQ = normalizeQuality(quality);
        for (ConversionEntry e : converterController.getConversionHistory()) {
            String entryUrl = urlValidator.normalizeUrl(e.getYoutubeUrl());
            if (entryUrl == null || !entryUrl.equalsIgnoreCase(normalizedUrl))
                continue;
            String entryFormat = e.getFormat() != null
                    ? e.getFormat()
                    : ConversionDuplicator.detectFormatFromEntry(e);
            if (!format.equalsIgnoreCase(entryFormat))
                continue;
            String entryQ = normalizeQuality(e.getQuality());
            if (!equalsIgnoreCaseSafe(wantedQ, entryQ))
                continue;
            if (e.hasError()) {
                return true;
            }
            String t = e.getTitle();
            if (t != null) {
                String lower = t.trim().toLowerCase();
                if (lower.startsWith("error:") || lower.startsWith("erro:")) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Normalizes quality strings for comparison.
     * 
     * @param q - Quality string
     * @return Normalized quality string
     */
    private String normalizeQuality(String q) {
        if (q == null || q.isBlank())
            return "best";
        String v = q.trim().toLowerCase();

        // "Best ( ... )" -> extract internal
        Matcher m = Pattern
                .compile("^best\\s*\\(([^)]+)\\)\\s*$", Pattern.CASE_INSENSITIVE)
                .matcher(v);
        if (m.find())
            v = m.group(1).trim();

        // "1080p+" -> "1080p"
        v = v.replaceAll("(\\d{3,4})p\\s*\\+$", "$1p");

        v = v.replaceAll("\\s+", " ");
        if (v.startsWith("best"))
            return "best";
        return v;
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
     * Shows a dialog to choose between converting all tracks/videos or just the
     * current one.
     *
     * @param youtubeUrl    - The YouTube URL
     * @param audioFormat   - The desired format
     * @param quality       - The selected quality
     * @param primaryStage  - The primary stage
     * @param isVideoFormat - Whether the format is video
     */
    private void showPlaylistDialog(String youtubeUrl, String audioFormat, String quality,
            Stage primaryStage, boolean isVideoFormat) {

        PlaylistDialog.Result result = PlaylistDialog.show(primaryStage, isVideoFormat);
        if (result == PlaylistDialog.Result.CANCEL) {
            return;
        }

        if (result == PlaylistDialog.Result.ALL) {
            if (isVideoFormat) {
                converterController.convertToMedia(youtubeUrl, downloadDirectory, audioFormat, quality);
            } else {
                converterController.convertToAudio(youtubeUrl, downloadDirectory, audioFormat, quality);
            }
        } else if (result == PlaylistDialog.Result.ONE) {
            String singleUrl = resolveSingleItemFromPlaylist(youtubeUrl);
            if (singleUrl == null || singleUrl.isBlank()) {
                singleUrl = removePlaylistParameters(youtubeUrl);
            }
            if (isVideoFormat) {
                converterController.convertToMediaSingle(singleUrl, downloadDirectory, audioFormat, quality);
            } else {
                converterController.convertToAudioSingle(singleUrl, downloadDirectory, audioFormat, quality);
            }
        }
    }

    /**
     * Resolves the URL of the first item in a playlist.
     * 
     * @param playlistUrl - The URL of the playlist
     * @return The URL of the first item in the playlist, or null if it cannot be
     *         resolved
     */
    private String resolveSingleItemFromPlaylist(String playlistUrl) {
        if (playlistUrl == null || playlistUrl.isBlank())
            return null;

        // YouTube: if the URL already has a video + list=, keep only the video
        String ytOnly = urlValidator.extractIndividualVideoUrl(playlistUrl);
        if (ytOnly != null && !ytOnly.equals(playlistUrl) && !urlValidator.isPlaylistUrl(ytOnly)) {
            return ytOnly;
        }

        // SoundCloud / others: extract the playlist and get the first track
        try {
            List<String> urls = converterController.getPlaylistProcessor().extractPlaylistUrls(playlistUrl);
            if (urls != null && !urls.isEmpty()) {
                return urls.get(0);
            }
        } catch (Exception e) {
            System.out.println("[ConversionHandler] Could not resolve first playlist item: " + e.getMessage());
        }
        return null;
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

    /**
     * Constructor for ConversionHandler.
     *
     * @param converterController  - The controller managing conversions
     * @param downloadDirectory    - The initial download directory
     * @param centerDialogFunction - Function to center dialogs
     */
    public ConversionHandler(ConverterController converterController, String downloadDirectory,
            BiConsumer<Stage, Dialog<?>> centerDialogFunction) {
        this.converterController = converterController;
        this.downloadDirectory = downloadDirectory;
        this.centerDialogFunction = centerDialogFunction;
    }

    /**
     * Compares two strings for equality, ignoring case and handling nulls.
     * 
     * @param a - first string
     * @param b - second string
     */
    private boolean equalsIgnoreCaseSafe(String a, String b) {
        if (a == null && b == null)
            return true;
        if (a == null || b == null)
            return false;
        return a.equalsIgnoreCase(b);
    }

    /**
     * Handles the conversion process based on the URL and format.
     *
     * @param youtubeUrl   - The YouTube URL to convert
     * @param audioFormat  - The desired audio format
     * @param primaryStage - The primary stage of the application
     */
    public void handleConvert(String youtubeUrl, String audioFormat, Stage primaryStage) {
        handleConvert(youtubeUrl, audioFormat, "Best", primaryStage);
    }

    /**
     * Shows an alert when the URL points to an image (unsupported media type).
     *
     * @param primaryStage - The primary stage for centering the dialog
     */
    private void showImageNotSupportedAlert(Stage primaryStage) {
        ImageUrlDialog.show(primaryStage, centerDialogFunction);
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
     * Validates if the input is a valid URL.
     *
     * @param url - The URL to validate
     * @return true if valid URL, false otherwise
     */
    private boolean isValidUrl(String url) {
        return urlValidator.isValidUrl(url);
    }
}